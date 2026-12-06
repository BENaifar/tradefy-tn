package tn.esprit.pi5eme.learning.coop;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.dto.response.ScenarioResponses.ScenarioStepResponse.ChoicePlayResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

public final class CoopDtos {

    private CoopDtos() {}

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateRoomRequest {
        private String scenarioCode;
        private String roomMode; // DUO (2 joueurs) | SQUAD (4 joueurs)

        public CreateRoomRequest(String scenarioCode) {
            this.scenarioCode = scenarioCode;
            this.roomMode = "DUO";
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FloorBriefRequest {
        @Size(max = 60)
        private String marketSignal; // SUPPORT, RESISTANCE, VOLATILITY_SPIKE, LIQUIDITY_DROP
        @Size(max = 30)
        private String recommendedBias; // BULLISH, BEARISH, NEUTRAL, PROTECT
        @NotBlank(message = "La note d'analyse est obligatoire.")
        @Size(max = 250, message = "La note ne peut pas dépasser 250 caractères.")
        private String note;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FloorPlanRequest {
        private BigDecimal maxExposurePercent;
        private boolean stopLossRequired = true;
        @NotBlank(message = "La recommandation stratégique est obligatoire.")
        @Size(max = 250, message = "La note ne peut pas dépasser 250 caractères.")
        private String strategyNote;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EndorseDecisionRequest {
        private boolean endorsed = true;
        @Size(max = 250)
        private String comment;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JoinRoomRequest {
        @NotBlank(message = "Le code d'invitation est obligatoire.")
        private String inviteCode;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProposeDecisionRequest {
        @Size(max = 80, message = "Identifiant de choix trop long.")
        private String choiceId;
        @Size(max = 24)
        private String action; // BUY_PERCENT | SHORT_PERCENT | HOLD | SELL_ALL (stratégie libre Lot 1)
        private BigDecimal capitalPercent;
        private BigDecimal stopLossPrice;
        private BigDecimal takeProfitPrice;
        @Size(max = 250, message = "La justification ne peut pas dépasser 250 caractères.")
        private String rationale;

        public ProposeDecisionRequest(String choiceId, String rationale) {
            this.choiceId = choiceId;
            this.rationale = rationale;
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ApproveDecisionRequest {
        @Size(max = 250)
        private String comment;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RejectDecisionRequest {
        @Size(max = 250)
        private String reason;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SendChatRequest {
        @NotBlank(message = "Le message ne peut pas être vide.")
        @Size(max = 300, message = "Message trop long (max 300 caractères).")
        private String content;
    }

    @Data
    @Builder
    public static class PlayerDto {
        private int seatIndex;
        private Long userId;
        private String pseudo;
        private String role;
        private boolean ready;
        private boolean connected;
    }

    @Data
    @Builder
    public static class AnalystBriefDto {
        private Long authorUserId;
        private String authorPseudo;
        private String marketSignal;
        private String recommendedBias;
        private String note;
        private Instant updatedAt;
    }

    @Data
    @Builder
    public static class StrategistPlanDto {
        private Long authorUserId;
        private String authorPseudo;
        private BigDecimal maxExposurePercent;
        private boolean stopLossRequired;
        private String strategyNote;
        private Instant updatedAt;
    }

    @Data
    @Builder
    public static class OpenRoomSummaryDto {
        private String roomId;
        private String inviteCode;
        private String roomMode;
        private String hostPseudo;
        private String scenarioCode;
        private String missionName;
        private String asset;
        private BigDecimal initialCapital;
        private int currentPlayers;
        private int maxPlayers;
        private String nextAssignedRole;
        private Instant createdAt;
    }

    @Data
    @Builder
    public static class PendingDecisionDto {
        private Long proposedByUserId;
        private String proposedByPseudo;
        private String choiceId;
        private String label;
        private String action;
        private BigDecimal capitalPercent;
        private boolean stopLoss;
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
        private List<String> riskViolations;
        private String rationale;
        private String status;
        private String rejectionReason;
        private String strategistStatus;
        private String strategistPseudo;
        private String strategistComment;
        private int referenceTickIndex;
        private Instant proposedAt;
    }

    @Data
    @Builder
    public static class ActivePositionDto {
        private String positionId;
        private int stepIndex;
        private String label;
        private String action;
        private BigDecimal capitalPercent;
        private BigDecimal exposedCapitalEur;
        private BigDecimal positionUnits;
        private String unitLabel;
        private BigDecimal entryPrice;
        private int entryTickIndex;
        private BigDecimal stopLossPrice;
        private BigDecimal takeProfitPrice;
        private BigDecimal currentPrice;
        private BigDecimal unrealizedPnlEur;
        private BigDecimal exitPrice;
        private BigDecimal realizedPnlEur;
        private String status;
        private String closeReason;
        private BigDecimal gapSlippageEur;
        private BigDecimal riskPercentOfCapital;
        private BigDecimal riskRewardRatio;
        private List<String> riskViolations;
        private Instant openedAt;
        private Instant closedAt;
    }

    @Data
    @Builder
    public static class WhatHappenedDto {
        private String decisionSummary;
        private String effectSummary;
        private String issueIdentified;
        private String whatToWatch;
    }

    @Data
    @Builder
    public static class DecisionFeedbackDto {
        private String decisionId;
        private int stepIndex;
        private String choiceId;
        private String choiceLabel;
        private String action;
        private BigDecimal capitalPercent;
        private boolean stopLoss;
        private BigDecimal capitalBefore;
        private BigDecimal currentBalance;
        private BigDecimal priceBefore;
        private BigDecimal executedPrice;
        private List<BigDecimal> recentPrices;
        private String stepSituation;
        private String traderPseudo;
        private String traderRationale;
        private String riskManagerPseudo;
        private String riskManagerComment;
        private BigDecimal stepPnl;
        private boolean ruleMet;
        private String evaluatedRule;
        private String verdictMessage;
        private String explanation;
        private String coachExplanation;
        private WhatHappenedDto whatHappened;
        private String learnedConcept;
        private String learnedConceptDetail;
        private BigDecimal riskScoreAtDecision;
    }

    @Data
    @Builder
    public static class DecisionHistoryItemDto {
        private String decisionId;
        private int stepIndex;
        private String choiceId;
        private String label;
        private String action;
        private String traderRationale;
        private String riskManagerDecision;
        private BigDecimal executedPrice;
        private BigDecimal stepPnl;
        private boolean ruleMet;
        private String explanation;
        private DecisionFeedbackDto replaySnapshot;
    }

    @Data
    @Builder
    public static class ScoringSummaryDto {
        private BigDecimal finalScore;
        private BigDecimal disciplineScore;
        private BigDecimal riskManagementScore;
        private BigDecimal pnlScore;
        private BigDecimal profitLoss;
        private BigDecimal returnPercent;
        private BigDecimal maxDrawdownPercent;
        private boolean passed;
        private String scoringFormula;
        private List<String> penaltiesApplied;
        private List<String> whatWentWell;
        private List<String> mistakesMade;
        private String whyExplanation;
        private List<String> howToImprove;
    }

    @Data
    @Builder
    public static class ChatMessageDto {
        private Long senderUserId;
        private String senderPseudo;
        private String content;
        private Instant sentAt;
        private boolean systemMessage;
    }

    @Data
    @Builder
    public static class CoopRoomStateDto {
        private String eventType;
        private String roomId;
        private String inviteCode;
        private String roomMode;
        private int maxPlayers;
        private int connectedCount;
        private String duelId;
        private String duelTeam;
        private String status;
        private String scenarioCode;
        private String missionName;
        private String asset;
        private long seed;
        private BigDecimal initialCapital;
        private BigDecimal teamCapital;
        private int currentStep;
        private int totalSteps;
        private int liveTickIndex;
        private int stepTickCount;
        private int maxTicksPerStep;
        private BigDecimal currentPrice;
        private List<BigDecimal> recentPrices;
        private String currentStepSituation;
        private BigDecimal currentDrawdownPercent;
        private List<ChoicePlayResponse> availableChoices;

        private PlayerDto player1;
        private PlayerDto player2;
        private PlayerDto player3;
        private PlayerDto player4;
        private List<PlayerDto> players;

        private AnalystBriefDto analystBrief;
        private StrategistPlanDto strategistPlan;
        private PendingDecisionDto pendingDecision;
        private ActivePositionDto activePosition;
        private DecisionFeedbackDto lastDecisionFeedback;
        private List<DecisionHistoryItemDto> decisionHistory;
        private ScoringSummaryDto scoringSummary;
        private List<ChatMessageDto> recentChat;
        private Instant timestamp;

        private static PlayerDto toPlayerDto(TradingRoom.RoomSeat seat) {
            if (seat == null || seat.getUserId() == null) {
                return null;
            }
            return PlayerDto.builder()
                    .seatIndex(seat.getSeatIndex())
                    .userId(seat.getUserId())
                    .pseudo(seat.getPseudo())
                    .role(seat.getRole().name())
                    .ready(seat.isReady())
                    .connected(seat.isConnected())
                    .build();
        }

        public static CoopRoomStateDto from(TradingRoom room, String eventType) {
            List<ChatMessageDto> chat;
            synchronized (room.getChatHistory()) {
                int start = Math.max(0, room.getChatHistory().size() - 40);
                chat = room.getChatHistory().subList(start, room.getChatHistory().size()).stream()
                        .map(m -> ChatMessageDto.builder()
                                .senderUserId(m.getSenderUserId())
                                .senderPseudo(m.getSenderPseudo())
                                .content(m.getContent())
                                .sentAt(m.getSentAt())
                                .systemMessage(m.isSystemMessage())
                                .build())
                        .collect(Collectors.toList());
            }

            PendingDecisionDto pendingDto = null;
            if (room.getPendingDecision() != null) {
                TradingRoom.PendingDecision pd = room.getPendingDecision();
                pendingDto = PendingDecisionDto.builder()
                        .proposedByUserId(pd.getProposedByUserId())
                        .proposedByPseudo(pd.getProposedByPseudo())
                        .choiceId(pd.getChoiceId())
                        .label(pd.getLabel())
                        .action(pd.getAction())
                        .capitalPercent(pd.getCapitalPercent())
                        .stopLoss(pd.isStopLoss())
                        .freeStrategy(pd.isFreeStrategy())
                        .referencePrice(pd.getReferencePrice())
                        .stopLossPrice(pd.getStopLossPrice())
                        .takeProfitPrice(pd.getTakeProfitPrice())
                        .exposedCapitalEur(pd.getExposedCapitalEur())
                        .positionUnits(pd.getPositionUnits())
                        .unitLabel(pd.getUnitLabel())
                        .potentialLossEur(pd.getPotentialLossEur())
                        .potentialGainEur(pd.getPotentialGainEur())
                        .riskPercentOfCapital(pd.getRiskPercentOfCapital())
                        .riskRewardRatio(pd.getRiskRewardRatio())
                        .currencyNote(pd.getCurrencyNote())
                        .riskViolations(pd.getRiskViolations())
                        .rationale(pd.getRationale())
                        .status(pd.getStatus())
                        .rejectionReason(pd.getRejectionReason())
                        .strategistStatus(pd.getStrategistStatus())
                        .strategistPseudo(pd.getStrategistPseudo())
                        .strategistComment(pd.getStrategistComment())
                        .referenceTickIndex(pd.getReferenceTickIndex())
                        .proposedAt(pd.getProposedAt())
                        .build();
            }

            ActivePositionDto activePosDto = null;
            if (room.getActivePosition() != null) {
                TradingRoom.ActivePosition ap = room.getActivePosition();
                activePosDto = ActivePositionDto.builder()
                        .positionId(ap.getPositionId())
                        .stepIndex(ap.getStepIndex())
                        .label(ap.getLabel())
                        .action(ap.getAction())
                        .capitalPercent(ap.getCapitalPercent())
                        .exposedCapitalEur(ap.getExposedCapitalEur())
                        .positionUnits(ap.getPositionUnits())
                        .unitLabel(ap.getUnitLabel())
                        .entryPrice(ap.getEntryPrice())
                        .entryTickIndex(ap.getEntryTickIndex())
                        .stopLossPrice(ap.getStopLossPrice())
                        .takeProfitPrice(ap.getTakeProfitPrice())
                        .currentPrice(ap.getCurrentPrice())
                        .unrealizedPnlEur(ap.getUnrealizedPnlEur())
                        .exitPrice(ap.getExitPrice())
                        .realizedPnlEur(ap.getRealizedPnlEur())
                        .status(ap.getStatus())
                        .closeReason(ap.getCloseReason())
                        .gapSlippageEur(ap.getGapSlippageEur())
                        .riskPercentOfCapital(ap.getRiskPercentOfCapital())
                        .riskRewardRatio(ap.getRiskRewardRatio())
                        .riskViolations(ap.getRiskViolations())
                        .openedAt(ap.getOpenedAt())
                        .closedAt(ap.getClosedAt())
                        .build();
            }

            AnalystBriefDto analystDto = null;
            if (room.getAnalystBrief() != null) {
                TradingRoom.AnalystBrief ab = room.getAnalystBrief();
                analystDto = AnalystBriefDto.builder()
                        .authorUserId(ab.getAuthorUserId())
                        .authorPseudo(ab.getAuthorPseudo())
                        .marketSignal(ab.getMarketSignal())
                        .recommendedBias(ab.getRecommendedBias())
                        .note(ab.getNote())
                        .updatedAt(ab.getUpdatedAt())
                        .build();
            }

            StrategistPlanDto strategistDto = null;
            if (room.getStrategistPlan() != null) {
                TradingRoom.StrategistPlan sp = room.getStrategistPlan();
                strategistDto = StrategistPlanDto.builder()
                        .authorUserId(sp.getAuthorUserId())
                        .authorPseudo(sp.getAuthorPseudo())
                        .maxExposurePercent(sp.getMaxExposurePercent())
                        .stopLossRequired(sp.isStopLossRequired())
                        .strategyNote(sp.getStrategyNote())
                        .updatedAt(sp.getUpdatedAt())
                        .build();
            }

            ScoringSummaryDto scoringDto = null;
            if (room.getScoringResult() != null) {
                ScenarioScoringEngine.ScoringResult sr = room.getScoringResult();
                scoringDto = ScoringSummaryDto.builder()
                        .finalScore(sr.getFinalScore())
                        .disciplineScore(sr.getDisciplineScore())
                        .riskManagementScore(sr.getRiskManagementScore())
                        .pnlScore(sr.getPnlScore())
                        .profitLoss(sr.getProfitLoss())
                        .returnPercent(sr.getReturnPercent())
                        .maxDrawdownPercent(sr.getMaxDrawdownPercent())
                        .passed(sr.isPassed())
                        .scoringFormula(ScenarioScoringEngine.SCORING_FORMULA_SUMMARY)
                        .penaltiesApplied(sr.getPenaltiesApplied())
                        .whatWentWell(sr.getWhatWentWell())
                        .mistakesMade(sr.getMistakesMade())
                        .whyExplanation(sr.getWhyExplanation())
                        .howToImprove(sr.getHowToImprove())
                        .build();
            }

            List<PlayerDto> occupiedPlayers = room.getSeats().stream()
                    .map(CoopRoomStateDto::toPlayerDto)
                    .filter(p -> p != null)
                    .collect(Collectors.toList());

            int displayTickCount = (room.getActivePosition() != null && "OPEN".equals(room.getActivePosition().getStatus()))
                    ? Math.max(0, room.getLiveTickIndex() - room.getActivePosition().getEntryTickIndex())
                    : room.getStepTickCount();

            return CoopRoomStateDto.builder()
                    .eventType(eventType)
                    .roomId(room.getRoomId())
                    .inviteCode(room.getInviteCode())
                    .roomMode(room.getRoomMode().name())
                    .maxPlayers(room.getMaxPlayers())
                    .connectedCount(occupiedPlayers.size())
                    .duelId(room.getDuelId())
                    .duelTeam(room.getDuelTeam())
                    .status(room.getStatus().name())
                    .scenarioCode(room.getScenarioCode())
                    .missionName(room.getMissionName())
                    .asset(room.getAsset())
                    .seed(room.getSeed())
                    .initialCapital(room.getInitialCapital())
                    .teamCapital(room.getTeamCapital())
                    .currentStep(room.getCurrentStep())
                    .totalSteps(room.getTotalSteps())
                    .liveTickIndex(room.getLiveTickIndex())
                    .stepTickCount(displayTickCount)
                    .maxTicksPerStep(15)
                    .currentPrice(room.getCurrentPrice())
                    .recentPrices(room.getRecentPrices() != null ? List.copyOf(room.getRecentPrices()) : List.of())
                    .currentStepSituation(room.getCurrentStepSituation())
                    .currentDrawdownPercent(room.getCurrentDrawdownPercent())
                    .availableChoices(room.getAvailableChoices())
                    .player1(toPlayerDto(room.getSeat(0)))
                    .player2(toPlayerDto(room.getSeat(1)))
                    .player3(toPlayerDto(room.getSeat(2)))
                    .player4(toPlayerDto(room.getSeat(3)))
                    .players(occupiedPlayers)
                    .analystBrief(analystDto)
                    .strategistPlan(strategistDto)
                    .pendingDecision(pendingDto)
                    .activePosition(activePosDto)
                    .lastDecisionFeedback(room.getLastDecisionFeedback())
                    .decisionHistory(List.copyOf(room.getDecisionHistory()))
                    .scoringSummary(scoringDto)
                    .recentChat(chat)
                    .timestamp(Instant.now())
                    .build();
        }
    }
}
