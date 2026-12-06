package tn.esprit.pi5eme.learning.coop;

import lombok.Getter;
import lombok.Setter;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.dto.response.ScenarioResponses.ScenarioStepResponse.ChoicePlayResponse;
import tn.esprit.pi5eme.learning.entity.ScenarioSessionDecision;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Représentation en mémoire d'une salle Trading Room multijoueur (2 joueurs DUO ou 4 joueurs SQUAD, non persistée en base SQL).
 */
@Getter
@Setter
public class TradingRoom {

    public enum RoomStatus {
        WAITING,
        READY,
        IN_PROGRESS,
        COMPLETED,
        CANCELLED
    }

    public enum RoomMode {
        DUO(2),
        SQUAD(4);

        private final int maxPlayers;

        RoomMode(int maxPlayers) {
            this.maxPlayers = maxPlayers;
        }

        public int getMaxPlayers() {
            return maxPlayers;
        }
    }

    public enum PlayerRole {
        TRADER,
        RISK_MANAGER,
        ANALYST,
        STRATEGIST
    }

    private final String roomId;
    private final String inviteCode;
    private final Instant createdAt;
    private Instant lastActivity;
    private final RoomMode roomMode;
    private final int maxPlayers;
    private final List<RoomSeat> seats = new ArrayList<>();
    private String duelId;
    private String duelTeam; // "A" | "B" si cette salle participe à un Duel 2v2

    public boolean isDuelRoom() {
        return duelId != null && !duelId.isBlank();
    }

    // Scénario & État partagé de la simulation
    private String scenarioCode;
    private String missionName;
    private String asset;
    private long seed;
    private BigDecimal initialCapital;
    private BigDecimal teamCapital;
    private RoomStatus status = RoomStatus.WAITING;

    private int currentStep = 0;
    private int totalSteps = 0;
    private String currentStepSituation;
    private BigDecimal currentPrice;
    private BigDecimal stepAnchorPrice;
    private BigDecimal stepVolatility = new BigDecimal("0.0030");
    private int liveTickIndex = 0;
    private int stepTickCount = 0;
    private List<BigDecimal> recentPrices = new ArrayList<>();
    private BigDecimal currentDrawdownPercent = BigDecimal.ZERO;
    private List<ChoicePlayResponse> availableChoices = new ArrayList<>();

    // Coordination Escouade (4 joueurs) sur l'étape courante
    private AnalystBrief analystBrief;
    private StrategistPlan strategistPlan;

    // Historique des décisions (réutilisé par ScenarioScoringEngine.compute)
    private final List<ScenarioSessionDecision> decisions = new ArrayList<>();
    private final List<CoopDtos.DecisionHistoryItemDto> decisionHistory = new ArrayList<>();

    // Décision en attente de validation du Risk Manager & position active surveillée (Lot 2)
    private PendingDecision pendingDecision;
    private ActivePosition activePosition;
    private CoopDtos.DecisionFeedbackDto lastDecisionFeedback;

    // Résultat collectif final (calculé via ScenarioScoringEngine)
    private ScenarioScoringEngine.ScoringResult scoringResult;

    // Chat d'équipe en mémoire (non persisté en base)
    private final List<ChatMessage> chatHistory = new ArrayList<>();

    // Verrou anti-double exécution concurrente
    private final AtomicBoolean decisionExecuting = new AtomicBoolean(false);

    public TradingRoom(String roomId, String inviteCode, Long creatorId, String creatorPseudo, long seed) {
        this(roomId, inviteCode, creatorId, creatorPseudo, seed, RoomMode.DUO);
    }

    public TradingRoom(String roomId, String inviteCode, Long creatorId, String creatorPseudo, long seed, RoomMode mode) {
        this.roomId = roomId;
        this.inviteCode = inviteCode;
        this.roomMode = mode != null ? mode : RoomMode.DUO;
        this.maxPlayers = this.roomMode.getMaxPlayers();
        this.seed = seed;
        this.createdAt = Instant.now();
        this.lastActivity = Instant.now();

        seats.add(new RoomSeat(1, PlayerRole.TRADER, creatorId, creatorPseudo));
        seats.add(new RoomSeat(2, PlayerRole.RISK_MANAGER, null, null));
        if (this.roomMode == RoomMode.SQUAD) {
            seats.add(new RoomSeat(3, PlayerRole.ANALYST, null, null));
            seats.add(new RoomSeat(4, PlayerRole.STRATEGIST, null, null));
        }
    }

    private RoomSeat seatOrNull(int index) {
        return index >= 0 && index < seats.size() ? seats.get(index) : null;
    }

    public Optional<RoomSeat> findSeatByUserId(Long userId) {
        if (userId == null) return Optional.empty();
        return seats.stream().filter(s -> userId.equals(s.getUserId())).findFirst();
    }

    public Optional<RoomSeat> findFirstEmptySeat() {
        return seats.stream().filter(s -> s.getUserId() == null).findFirst();
    }

    public Optional<RoomSeat> findSeatByRole(PlayerRole role) {
        if (role == null) return Optional.empty();
        return seats.stream().filter(s -> s.getRole() == role && s.getUserId() != null).findFirst();
    }

    public int getOccupiedCount() {
        return (int) seats.stream().filter(s -> s.getUserId() != null).count();
    }

    public boolean isFull() {
        return seats.stream().allMatch(s -> s.getUserId() != null);
    }

    public boolean isMember(Long userId) {
        return findSeatByUserId(userId).isPresent();
    }

    public PlayerRole getRoleOf(Long userId) {
        return findSeatByUserId(userId).map(RoomSeat::getRole).orElse(null);
    }

    public boolean isAllReady() {
        return !seats.isEmpty() && seats.stream().allMatch(s -> s.getUserId() != null && s.isReady());
    }

    public boolean isBothReady() {
        return isAllReady();
    }

    public void resetAllReadiness() {
        seats.forEach(s -> s.setReady(false));
    }

    public void clearFloorInsights() {
        this.analystBrief = null;
        this.strategistPlan = null;
    }

    // Accesseurs rétrocompatibles Player 1..4 délégant sur seats
    public Long getPlayer1Id() { RoomSeat s = seatOrNull(0); return s != null ? s.getUserId() : null; }
    public String getPlayer1Pseudo() { RoomSeat s = seatOrNull(0); return s != null ? s.getPseudo() : null; }
    public PlayerRole getPlayer1Role() { RoomSeat s = seatOrNull(0); return s != null ? s.getRole() : PlayerRole.TRADER; }
    public boolean isPlayer1Ready() { RoomSeat s = seatOrNull(0); return s != null && s.isReady(); }
    public void setPlayer1Ready(boolean ready) { RoomSeat s = seatOrNull(0); if (s != null) s.setReady(ready); }
    public boolean isPlayer1Connected() { RoomSeat s = seatOrNull(0); return s != null && s.isConnected(); }
    public void setPlayer1Connected(boolean connected) { RoomSeat s = seatOrNull(0); if (s != null) s.setConnected(connected); }

    public Long getPlayer2Id() { RoomSeat s = seatOrNull(1); return s != null ? s.getUserId() : null; }
    public void setPlayer2Id(Long id) { RoomSeat s = seatOrNull(1); if (s != null) s.setUserId(id); }
    public String getPlayer2Pseudo() { RoomSeat s = seatOrNull(1); return s != null ? s.getPseudo() : null; }
    public void setPlayer2Pseudo(String pseudo) { RoomSeat s = seatOrNull(1); if (s != null) s.setPseudo(pseudo); }
    public PlayerRole getPlayer2Role() { RoomSeat s = seatOrNull(1); return s != null ? s.getRole() : PlayerRole.RISK_MANAGER; }
    public boolean isPlayer2Ready() { RoomSeat s = seatOrNull(1); return s != null && s.isReady(); }
    public void setPlayer2Ready(boolean ready) { RoomSeat s = seatOrNull(1); if (s != null) s.setReady(ready); }
    public boolean isPlayer2Connected() { RoomSeat s = seatOrNull(1); return s != null && s.isConnected(); }
    public void setPlayer2Connected(boolean connected) { RoomSeat s = seatOrNull(1); if (s != null) s.setConnected(connected); }

    public RoomSeat getSeat(int index) {
        return seatOrNull(index);
    }

    public void touch() {
        this.lastActivity = Instant.now();
    }

    @Getter
    @Setter
    public static class RoomSeat {
        private final int seatIndex;
        private final PlayerRole role;
        private Long userId;
        private String pseudo;
        private boolean ready;
        private boolean connected;

        public RoomSeat(int seatIndex, PlayerRole role, Long userId, String pseudo) {
            this.seatIndex = seatIndex;
            this.role = role;
            this.userId = userId;
            this.pseudo = pseudo;
        }
    }

    @Getter
    @Setter
    public static class AnalystBrief {
        private final Long authorUserId;
        private final String authorPseudo;
        private final String marketSignal;
        private final String recommendedBias;
        private final String note;
        private final Instant updatedAt;

        public AnalystBrief(Long authorUserId, String authorPseudo, String marketSignal, String recommendedBias, String note) {
            this.authorUserId = authorUserId;
            this.authorPseudo = authorPseudo;
            this.marketSignal = marketSignal;
            this.recommendedBias = recommendedBias;
            this.note = note;
            this.updatedAt = Instant.now();
        }
    }

    @Getter
    @Setter
    public static class StrategistPlan {
        private final Long authorUserId;
        private final String authorPseudo;
        private final BigDecimal maxExposurePercent;
        private final boolean stopLossRequired;
        private final String strategyNote;
        private final Instant updatedAt;

        public StrategistPlan(Long authorUserId, String authorPseudo, BigDecimal maxExposurePercent, boolean stopLossRequired, String strategyNote) {
            this.authorUserId = authorUserId;
            this.authorPseudo = authorPseudo;
            this.maxExposurePercent = maxExposurePercent;
            this.stopLossRequired = stopLossRequired;
            this.strategyNote = strategyNote;
            this.updatedAt = Instant.now();
        }
    }

    @Getter
    @Setter
    public static class PendingDecision {
        private final Long proposedByUserId;
        private final String proposedByPseudo;
        private final String choiceId;
        private final String label;
        private final String action;
        private final BigDecimal capitalPercent;
        private final boolean stopLoss;
        private boolean freeStrategy;
        private BigDecimal referencePrice;
        private BigDecimal stopLossPrice;
        private BigDecimal takeProfitPrice;
        private BigDecimal exposedCapitalEur;
        private BigDecimal positionUnits;
        private String unitLabel;
        private BigDecimal potentialLossEur;
        private BigDecimal potentialGainEur;
        private BigDecimal riskPercentOfCapital;
        private BigDecimal riskRewardRatio;
        private String currencyNote;
        private List<String> riskViolations = List.of();
        private final String rationale;
        private String status; // PROPOSED, APPROVED, REJECTED
        private String rejectionReason;
        private String strategistStatus = "PENDING"; // PENDING, ENDORSED, CONCERN
        private String strategistPseudo;
        private String strategistComment;
        private int referenceTickIndex;
        private final Instant proposedAt;
        private final AtomicBoolean executed = new AtomicBoolean(false);

        public PendingDecision(
                Long proposedByUserId,
                String proposedByPseudo,
                String choiceId,
                String label,
                String action,
                BigDecimal capitalPercent,
                boolean stopLoss,
                String rationale) {
            this.proposedByUserId = proposedByUserId;
            this.proposedByPseudo = proposedByPseudo;
            this.choiceId = choiceId;
            this.label = label;
            this.action = action;
            this.capitalPercent = capitalPercent;
            this.stopLoss = stopLoss;
            this.rationale = rationale;
            this.status = "PROPOSED";
            this.proposedAt = Instant.now();
        }
    }

    @Getter
    public static class ChatMessage {
        private final Long senderUserId;
        private final String senderPseudo;
        private final String content;
        private final Instant sentAt;
        private final boolean systemMessage;

        public ChatMessage(Long senderUserId, String senderPseudo, String content, boolean systemMessage) {
            this.senderUserId = senderUserId;
            this.senderPseudo = senderPseudo;
            this.content = content;
            this.sentAt = Instant.now();
            this.systemMessage = systemMessage;
        }
    }

    @Getter
    @Setter
    public static class ActivePosition {
        private final String positionId;
        private final int stepIndex;
        private final String label;
        private final String action; // BUY_PERCENT | SHORT_PERCENT
        private final BigDecimal capitalPercent;
        private final BigDecimal exposedCapitalEur;
        private final BigDecimal positionUnits;
        private final String unitLabel;
        private final BigDecimal entryPrice;
        private final int entryTickIndex;
        private final BigDecimal stopLossPrice;
        private final BigDecimal takeProfitPrice;
        private BigDecimal currentPrice;
        private BigDecimal unrealizedPnlEur = BigDecimal.ZERO;
        private BigDecimal exitPrice;
        private BigDecimal realizedPnlEur;
        private String status = "OPEN"; // OPEN, CLOSED_SL, CLOSED_TP, CLOSED_MANUAL, CLOSED_STEP_END
        private String closeReason;
        private BigDecimal gapSlippageEur = BigDecimal.ZERO;
        private final Instant openedAt = Instant.now();
        private Instant closedAt;
        private final String proposedByPseudo;
        private final String approvedByPseudo;
        private final String traderRationale;
        private final String riskManagerComment;
        private final BigDecimal riskPercentOfCapital;
        private final BigDecimal riskRewardRatio;
        private final List<String> riskViolations;
        private final AtomicBoolean closing = new AtomicBoolean(false);

        public ActivePosition(
                String positionId,
                int stepIndex,
                String label,
                String action,
                BigDecimal capitalPercent,
                BigDecimal exposedCapitalEur,
                BigDecimal positionUnits,
                String unitLabel,
                BigDecimal entryPrice,
                int entryTickIndex,
                BigDecimal stopLossPrice,
                BigDecimal takeProfitPrice,
                String proposedByPseudo,
                String approvedByPseudo,
                String traderRationale,
                String riskManagerComment,
                BigDecimal riskPercentOfCapital,
                BigDecimal riskRewardRatio,
                List<String> riskViolations) {
            this.positionId = positionId;
            this.stepIndex = stepIndex;
            this.label = label;
            this.action = action;
            this.capitalPercent = capitalPercent;
            this.exposedCapitalEur = exposedCapitalEur;
            this.positionUnits = positionUnits;
            this.unitLabel = unitLabel;
            this.entryPrice = entryPrice;
            this.entryTickIndex = entryTickIndex;
            this.stopLossPrice = stopLossPrice;
            this.takeProfitPrice = takeProfitPrice;
            this.currentPrice = entryPrice;
            this.proposedByPseudo = proposedByPseudo;
            this.approvedByPseudo = approvedByPseudo;
            this.traderRationale = traderRationale;
            this.riskManagerComment = riskManagerComment;
            this.riskPercentOfCapital = riskPercentOfCapital;
            this.riskRewardRatio = riskRewardRatio;
            this.riskViolations = riskViolations != null ? riskViolations : List.of();
        }
    }
}
