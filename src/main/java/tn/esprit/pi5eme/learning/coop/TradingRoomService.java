package tn.esprit.pi5eme.learning.coop;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import tn.esprit.pi5eme.learning.coop.TradingRoom.ActivePosition;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ConflictException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.PriceEngine;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.coop.CoopDtos.*;
import tn.esprit.pi5eme.learning.coop.TradingRoom.AnalystBrief;
import tn.esprit.pi5eme.learning.coop.TradingRoom.ChatMessage;
import tn.esprit.pi5eme.learning.coop.TradingRoom.PendingDecision;
import tn.esprit.pi5eme.learning.coop.TradingRoom.PlayerRole;
import tn.esprit.pi5eme.learning.coop.TradingRoom.RoomMode;
import tn.esprit.pi5eme.learning.coop.TradingRoom.RoomSeat;
import tn.esprit.pi5eme.learning.coop.TradingRoom.RoomStatus;
import tn.esprit.pi5eme.learning.coop.TradingRoom.StrategistPlan;
import tn.esprit.pi5eme.learning.dto.response.ScenarioResponses.ScenarioStepResponse.ChoicePlayResponse;
import tn.esprit.pi5eme.learning.entity.ScenarioSessionDecision;
import tn.esprit.pi5eme.learning.enums.ChoiceAction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.regex.Pattern;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TradingRoomService {

    private final SimpMessagingTemplate messagingTemplate;

    private final ConcurrentHashMap<String, TradingRoom> rooms = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> codeToRoom = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, String> userActiveRoom = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Instant> lastChatByUser = new ConcurrentHashMap<>();

    private final SecureRandom secureRandom = new SecureRandom();

    private static final int MAX_CHAT_MESSAGES = 100;
    private static final int MAX_MSG_LENGTH = 300;
    private static final long CHAT_RATE_LIMIT_MS = 400;
    static final int MAX_TICKS_PER_STEP = 15;
    private static final int MAX_LIVE_PRICE_HISTORY = 60;
    private static final BigDecimal MAX_PROPOSAL_DRIFT_RATIO = new BigDecimal("0.0060");

    @Value("${app.coop.room-timeout-minutes:60}")
    private long roomTimeoutMinutes;

    @Value("${app.coop.live-tick-enabled:true}")
    private boolean liveTickEnabled = true;

    public interface DuelLifecycleObserver {
        void onRoomCompleted(TradingRoom room);
        void onRoomPresenceChanged(TradingRoom room);
        void onUserAbandonedInProgressRoom(TradingRoom room, Long userId, String pseudo);
    }

    private volatile DuelLifecycleObserver duelObserver;

    public void setDuelObserver(DuelLifecycleObserver observer) {
        this.duelObserver = observer;
    }

    public boolean isUserActiveInAnyRoom(Long userId) {
        return userId != null && findActiveRoomForUser(userId).isPresent();
    }

    // ==================== ROOM CREATION & JOIN ====================

    public TradingRoom createRoom(User creator, String scenarioCode) {
        return createRoom(creator, scenarioCode, "DUO");
    }

    public TradingRoom createRoom(User creator, String scenarioCode, String roomModeStr) {
        String existingRoomId = userActiveRoom.get(creator.getId());
        if (existingRoomId != null) {
            TradingRoom existing = rooms.get(existingRoomId);
            if (existing != null && existing.getStatus() != RoomStatus.COMPLETED
                    && existing.getStatus() != RoomStatus.CANCELLED) {
                throw new ConflictException("You are already in an active room (" + existing.getInviteCode() + "). Leave it before creating a new one.");
            }
            userActiveRoom.remove(creator.getId());
        }

        String resolvedCode = (scenarioCode == null || scenarioCode.isBlank()) ? "COOP_FLASH_CRASH" : scenarioCode.trim();
        MarketScenarioCatalog.ScenarioDefinition scenarioDef = MarketScenarioCatalog.findByCode(resolvedCode)
                .orElseThrow(() -> new ResourceNotFoundException("Scenario not found: " + resolvedCode));

        RoomMode mode = ("SQUAD".equalsIgnoreCase(roomModeStr) || "FLOOR".equalsIgnoreCase(roomModeStr) || "4".equals(roomModeStr))
                ? RoomMode.SQUAD
                : RoomMode.DUO;

        String roomId = generateRoomId();
        String inviteCode = generateUniqueInviteCode();
        String pseudo = formatPseudo(creator);
        long sharedSeed = System.currentTimeMillis() + secureRandom.nextInt(500000);

        TradingRoom room = new TradingRoom(roomId, inviteCode, creator.getId(), pseudo, sharedSeed, mode);
        room.setScenarioCode(scenarioDef.getCode());
        room.setMissionName(scenarioDef.getTitle());
        room.setAsset(scenarioDef.getPrimaryAsset());
        room.setInitialCapital(scenarioDef.getInitialCapital());
        room.setTeamCapital(scenarioDef.getInitialCapital());
        room.setTotalSteps(scenarioDef.getSteps() != null ? scenarioDef.getSteps().size() : 0);
        room.setPlayer1Connected(true);

        rooms.put(roomId, room);
        codeToRoom.put(inviteCode, roomId);
        userActiveRoom.put(creator.getId(), roomId);

        if (mode == RoomMode.SQUAD) {
            addSystemMessage(room, "Squad Floor (4 players) created by " + pseudo + " (Role: Trader). Waiting for the Risk Manager, the Analyst and the Strategist...");
        } else {
            addSystemMessage(room, "Duo room created by " + pseudo + " (Role: Trader). Waiting for the Risk Manager...");
        }
        log.info("[CO-OP] {} room created {} (code={}) by userId={}", mode, roomId, inviteCode, creator.getId());
        return room;
    }

    public List<OpenRoomSummaryDto> listOpenRooms(Long currentUserId, String modeFilter) {
        return rooms.values().stream()
                .filter(r -> r.getStatus() == RoomStatus.WAITING && !r.isFull() && !r.isDuelRoom())
                .filter(r -> modeFilter == null || modeFilter.isBlank() || r.getRoomMode().name().equalsIgnoreCase(modeFilter.trim()))
                .filter(r -> currentUserId == null || !r.isMember(currentUserId))
                .sorted(Comparator.comparing(TradingRoom::getCreatedAt).reversed())
                .map(r -> {
                    String nextRole = r.findFirstEmptySeat().map(s -> roleDisplayName(s.getRole())).orElse("Full");
                    return OpenRoomSummaryDto.builder()
                            .roomId(r.getRoomId())
                            .inviteCode(r.getInviteCode())
                            .roomMode(r.getRoomMode().name())
                            .hostPseudo(r.getPlayer1Pseudo())
                            .scenarioCode(r.getScenarioCode())
                            .missionName(r.getMissionName())
                            .asset(r.getAsset())
                            .initialCapital(r.getInitialCapital())
                            .currentPlayers(r.getOccupiedCount())
                            .maxPlayers(r.getMaxPlayers())
                            .nextAssignedRole(nextRole)
                            .createdAt(r.getCreatedAt())
                            .build();
                })
                .collect(Collectors.toList());
    }

    /**
     * Crée une salle CO-OP suite à l'acceptation explicite d'une invitation de matchmaking.
     */
    public TradingRoom createMatchedRoom(User player1, User player2, String scenarioCode) {
        if (player1 == null || player2 == null || player1.getId().equals(player2.getId())) {
            throw new BadRequestException("Two different students are required to create a room.");
        }
        TradingRoom room = createRoom(player1, scenarioCode, "DUO");
        synchronized (room) {
            String p2Pseudo = formatPseudo(player2);
            room.setPlayer2Id(player2.getId());
            room.setPlayer2Pseudo(p2Pseudo);
            room.setPlayer2Connected(true);
            room.setStatus(RoomStatus.READY);
            room.touch();
            userActiveRoom.put(player2.getId(), room.getRoomId());
            addSystemMessage(room, p2Pseudo + " accepted the invitation (Role: Risk Manager). Click \"I'm ready\" to start!");
        }
        return room;
    }

    public TradingRoom joinRoom(User joiner, String inviteCode) {
        if (inviteCode == null || inviteCode.isBlank()) {
            throw new BadRequestException("The invitation code is required.");
        }
        String normalizedCode = inviteCode.toUpperCase().trim();
        String roomId = codeToRoom.get(normalizedCode);
        if (roomId == null) {
            throw new ResourceNotFoundException("Invalid invitation code or room not found.");
        }

        TradingRoom room = rooms.get(roomId);
        if (room == null || room.getStatus() == RoomStatus.CANCELLED || room.getStatus() == RoomStatus.COMPLETED) {
            throw new BadRequestException("This room is no longer available.");
        }

        synchronized (room) {
            Optional<RoomSeat> existingSeat = room.findSeatByUserId(joiner.getId());
            if (existingSeat.isPresent()) {
                RoomSeat seat = existingSeat.get();
                if (seat.getSeatIndex() == 1) {
                    throw new BadRequestException("You already created this room (Trader role). You cannot join it in two roles.");
                }
                seat.setConnected(true);
                room.touch();
                broadcastRoomUpdate(room, "PLAYER_CONNECTED");
                return room;
            }

            if (room.isFull()) {
                throw new ConflictException("This room is already full (" + room.getOccupiedCount() + "/" + room.getMaxPlayers() + " players).");
            }

            String existingRoomId = userActiveRoom.get(joiner.getId());
            if (existingRoomId != null && !existingRoomId.equals(roomId)) {
                TradingRoom existing = rooms.get(existingRoomId);
                if (existing != null && existing.getStatus() != RoomStatus.COMPLETED
                        && existing.getStatus() != RoomStatus.CANCELLED) {
                    throw new ConflictException("You are already taking part in another active room (" + existing.getInviteCode() + ").");
                }
                userActiveRoom.remove(joiner.getId());
            }

            RoomSeat targetSeat = room.findFirstEmptySeat()
                    .orElseThrow(() -> new ConflictException("This room is already full."));

            String pseudo = formatPseudo(joiner);
            targetSeat.setUserId(joiner.getId());
            targetSeat.setPseudo(pseudo);
            targetSeat.setConnected(true);
            targetSeat.setReady(false);

            room.setStatus(room.isFull() ? RoomStatus.READY : RoomStatus.WAITING);
            room.touch();

            userActiveRoom.put(joiner.getId(), roomId);

            addSystemMessage(room, pseudo + " joined the room (" + roleDisplayName(targetSeat.getRole()) + " — " + room.getOccupiedCount() + "/" + room.getMaxPlayers() + "). "
                    + (room.isFull() ? "Team complete: click \"I'm ready\"!" : "Waiting for the other teammates."));
            log.info("[CO-OP] userId={} joined room {} as {}", joiner.getId(), roomId, targetSeat.getRole());
            broadcastRoomUpdate(room, "PLAYER_JOINED");
            return room;
        }
    }

    // ==================== READY & START ====================

    public TradingRoom setReady(Long userId, boolean ready) {
        TradingRoom room = getActiveRoomOfUser(userId);
        synchronized (room) {
            if (room.getStatus() == RoomStatus.IN_PROGRESS || room.getStatus() == RoomStatus.COMPLETED) {
                return room;
            }
            RoomSeat seat = room.findSeatByUserId(userId)
                    .orElseThrow(() -> new AccessDeniedException("You are not a member of this room."));
            seat.setReady(ready);
            room.touch();

            addSystemMessage(room, seat.getPseudo() + (ready ? " is ready!" : " is no longer ready."));
            broadcastRoomUpdate(room, "PLAYER_READY");

            if (!room.isDuelRoom() && room.isFull() && room.isAllReady() && (room.getStatus() == RoomStatus.READY || room.getStatus() == RoomStatus.WAITING)) {
                startMissionInternal(room);
            }
            return room;
        }
    }

    public TradingRoom startMissionManually(Long userId) {
        TradingRoom room = getActiveRoomOfUser(userId);
        synchronized (room) {
            if (room.isDuelRoom()) {
                throw new BadRequestException("A 2v2 Duel must be started from the Duel lobby once all 4 players are ready.");
            }
            if (!room.isFull()) {
                throw new BadRequestException("Waiting for all participants (" + room.getOccupiedCount() + "/" + room.getMaxPlayers() + ") to start the mission.");
            }
            if (!room.isAllReady()) {
                throw new BadRequestException("All participants (" + room.getMaxPlayers() + "/" + room.getMaxPlayers() + ") must have accepted and be ready before starting.");
            }
            if (room.getStatus() != RoomStatus.IN_PROGRESS) {
                startMissionInternal(room);
            }
            return room;
        }
    }

    private void startMissionInternal(TradingRoom room) {
        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(room.getScenarioCode())
                .orElseThrow(() -> new ResourceNotFoundException("Scenario not found: " + room.getScenarioCode()));

        room.setStatus(RoomStatus.IN_PROGRESS);
        room.setCurrentStep(1);
        room.setTotalSteps(def.getSteps().size());
        room.setTeamCapital(def.getInitialCapital());
        room.setInitialCapital(def.getInitialCapital());
        room.setLiveTickIndex(0);
        room.setActivePosition(null);
        loadStepState(room, def, 1);

        room.touch();
        addSystemMessage(room, "Mission started: " + def.getTitle() + "! Step 1/" + def.getSteps().size());
        broadcastRoomUpdate(room, "GAME_STARTED");
        broadcastScenarioUpdate(room);
        log.info("[CO-OP] Mission started for room {} (seed={})", room.getRoomId(), room.getSeed());
    }

    private void loadStepState(TradingRoom room, MarketScenarioCatalog.ScenarioDefinition def, int stepIndex) {
        MarketScenarioCatalog.StepDefinition step = def.getSteps().stream()
                .filter(s -> s.getIndex() == stepIndex)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Step " + stepIndex + " not found"));

        boolean preserveLiveContinuity = (room.isDuelRoom() && room.getCurrentPrice() != null)
                || (stepIndex > 1 && room.getLiveTickIndex() > 0 && room.getCurrentPrice() != null);
        BigDecimal stepAnchor = preserveLiveContinuity
                ? room.getCurrentPrice()
                : PriceEngine.computeTickPrice(room.getSeed(), def.getBasePrice(), def.getTickVolatility(), stepIndex);
        List<BigDecimal> recent;
        if (preserveLiveContinuity && room.getRecentPrices() != null && !room.getRecentPrices().isEmpty()) {
            recent = new ArrayList<>(room.getRecentPrices());
        } else {
            recent = new ArrayList<>(PriceEngine.generateRecentTicks(room.getSeed(), def.getBasePrice(), def.getTickVolatility(), stepIndex, 5));
        }
        List<ChoicePlayResponse> choices = step.getChoices().stream()
                .map(c -> ChoicePlayResponse.builder()
                        .choiceId(c.getId())
                        .label(c.getLabel())
                        .action(c.getAction())
                        .capitalPercent(c.getCapitalPercent())
                        .stopLoss(c.isStopLoss())
                        .build())
                .collect(Collectors.toList());

        room.setCurrentStep(stepIndex);
        room.setStepAnchorPrice(stepAnchor);
        room.setStepVolatility(def.getTickVolatility() != null ? def.getTickVolatility() : new BigDecimal("0.0030"));
        room.setStepTickCount(0);
        room.setCurrentPrice(stepAnchor);
        room.setRecentPrices(recent);
        room.setCurrentStepSituation(step.getSituation());
        room.setAvailableChoices(choices);
        room.setCurrentDrawdownPercent(computeDrawdown(room.getInitialCapital(), room.getDecisions()));
        room.clearFloorInsights();
    }

    // ==================== ESCOUADE FLOOR ROLES (ANALYST & STRATEGIST) ====================

    public CoopRoomStateDto submitAnalystBrief(Long userId, FloorBriefRequest request) {
        TradingRoom room = getActiveRoomOfUser(userId);
        synchronized (room) {
            assertInProgress(room);
            if (room.getRoleOf(userId) != PlayerRole.ANALYST) {
                throw new AccessDeniedException("Only the Market Analyst can do this.");
            }
            RoomSeat seat = room.findSeatByUserId(userId).orElseThrow();
            String signal = sanitize(request.getMarketSignal());
            String bias = sanitize(request.getRecommendedBias());
            String note = sanitize(request.getNote());
            room.setAnalystBrief(new AnalystBrief(
                    userId,
                    seat.getPseudo(),
                    signal.isBlank() ? "SURVEILLANCE" : signal,
                    bias.isBlank() ? "NEUTRAL" : bias,
                    note
            ));
            room.touch();
            addSystemMessage(room, seat.getPseudo() + " (Analyst) shares a market reading [" + (bias.isBlank() ? "NEUTRAL" : bias) + "] : " + note);
            CoopRoomStateDto dto = CoopRoomStateDto.from(room, "FLOOR_ANALYST_BRIEF");
            broadcastRoomDto(room, dto);
            return dto;
        }
    }

    public CoopRoomStateDto submitStrategistPlan(Long userId, FloorPlanRequest request) {
        TradingRoom room = getActiveRoomOfUser(userId);
        synchronized (room) {
            assertInProgress(room);
            if (room.getRoleOf(userId) != PlayerRole.STRATEGIST) {
                throw new AccessDeniedException("Only the team's Strategist can do this.");
            }
            RoomSeat seat = room.findSeatByUserId(userId).orElseThrow();
            BigDecimal maxExp = request.getMaxExposurePercent() != null
                    ? request.getMaxExposurePercent().max(BigDecimal.valueOf(5)).min(BigDecimal.valueOf(100))
                    : BigDecimal.valueOf(15);
            String note = sanitize(request.getStrategyNote());
            room.setStrategistPlan(new StrategistPlan(
                    userId,
                    seat.getPseudo(),
                    maxExp,
                    request.isStopLossRequired(),
                    note
            ));
            room.touch();
            addSystemMessage(room, seat.getPseudo() + " (Strategist) sets the framework: max exposure " + maxExp + "%" + (request.isStopLossRequired() ? ", stop-loss required" : "") + " — " + note);
            CoopRoomStateDto dto = CoopRoomStateDto.from(room, "FLOOR_STRATEGIST_PLAN");
            broadcastRoomDto(room, dto);
            return dto;
        }
    }

    public CoopRoomStateDto endorseDecision(Long userId, boolean endorsed, String comment) {
        TradingRoom room = getActiveRoomOfUser(userId);
        synchronized (room) {
            assertInProgress(room);
            if (room.getRoleOf(userId) != PlayerRole.STRATEGIST) {
                throw new AccessDeniedException("Only the Strategist can do this.");
            }
            PendingDecision pd = room.getPendingDecision();
            if (pd == null || !"PROPOSED".equals(pd.getStatus())) {
                throw new BadRequestException("No Trader proposal is currently under review.");
            }
            RoomSeat seat = room.findSeatByUserId(userId).orElseThrow();
            String safeComment = sanitize(comment);
            if (safeComment.isBlank()) {
                safeComment = endorsed ? "Proposal consistent with the team strategy." : "Exposure or timing needs adjusting to fit the team plan.";
            }
            pd.setStrategistStatus(endorsed ? "ENDORSED" : "CONCERN");
            pd.setStrategistPseudo(seat.getPseudo());
            pd.setStrategistComment(safeComment);
            room.touch();
            addSystemMessage(room, seat.getPseudo() + " (Strategist): " + (endorsed ? "✓ Endorsed" : "⚠️ Strategic reservation") + " — " + safeComment);
            CoopRoomStateDto dto = CoopRoomStateDto.from(room, "DECISION_ENDORSED");
            broadcastRoomDto(room, dto);
            return dto;
        }
    }

    // ==================== TRADER & RISK MANAGER WORKFLOW ====================

    public CoopRoomStateDto proposeDecision(Long userId, ProposeDecisionRequest request) {
        TradingRoom room = getActiveRoomOfUser(userId);
        synchronized (room) {
            assertInProgress(room);
            if (room.getRoleOf(userId) != PlayerRole.TRADER) {
                throw new AccessDeniedException("Only the Trader / Analyst can do this.");
            }
            if (room.getActivePosition() != null && "OPEN".equals(room.getActivePosition().getStatus())) {
                throw new ConflictException("A position is already open and being monitored live. Wait for the SL/TP to trigger or close it at market.");
            }
            if (room.getPendingDecision() != null && "PROPOSED".equals(room.getPendingDecision().getStatus())) {
                throw new ConflictException("A proposal is already awaiting the Risk Manager's approval.");
            }

            MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(room.getScenarioCode())
                    .orElseThrow(() -> new ResourceNotFoundException("Scenario not found"));
            MarketScenarioCatalog.StepDefinition step = def.getSteps().stream()
                    .filter(s -> s.getIndex() == room.getCurrentStep())
                    .findFirst()
                    .orElseThrow(() -> new BadRequestException("Invalid current step."));

            BigDecimal refPrice = room.getCurrentPrice() != null ? room.getCurrentPrice() : def.getBasePrice();
            PendingDecision pd;
            String summaryAction;

            boolean hasChoiceId = request.getChoiceId() != null && !request.getChoiceId().isBlank();
            if (hasChoiceId && room.isDuelRoom()) {
                throw new BadRequestException("In a ranked 2v2 Duel, only the free strategy is allowed (no predefined guided choices).");
            }
            if (hasChoiceId) {
                MarketScenarioCatalog.ChoiceDefinition chosen = step.getChoices().stream()
                        .filter(c -> c.getId().equalsIgnoreCase(request.getChoiceId().trim()))
                        .findFirst()
                        .orElseThrow(() -> new BadRequestException("Invalid choice for the current step: " + request.getChoiceId()));

                String safeRationale = sanitize(request.getRationale());
                if (safeRationale.isBlank()) {
                    safeRationale = chosen.getLabel();
                }

                CoopRiskCalculator.RiskEvaluation eval = CoopRiskCalculator.validateAndCompute(
                        room.getAsset(),
                        room.getTeamCapital(),
                        refPrice,
                        chosen.getAction(),
                        chosen.getCapitalPercent(),
                        null,
                        null,
                        room.getStrategistPlan()
                );
                List<String> violations = CoopRiskCalculator.collectRiskViolations(
                        chosen.getCapitalPercent(),
                        chosen.isStopLoss() || chosen.getAction() == ChoiceAction.HOLD || chosen.getAction() == ChoiceAction.SELL_ALL,
                        null,
                        null,
                        room.getStrategistPlan()
                );

                pd = new PendingDecision(
                        userId,
                        room.getPlayer1Pseudo(),
                        chosen.getId(),
                        chosen.getLabel(),
                        chosen.getAction().name(),
                        chosen.getCapitalPercent(),
                        chosen.isStopLoss(),
                        safeRationale
                );
                pd.setFreeStrategy(false);
                pd.setReferencePrice(refPrice);
                pd.setExposedCapitalEur(eval.exposedCapitalEur());
                pd.setPositionUnits(eval.positionUnits());
                pd.setUnitLabel(eval.unitLabel());
                pd.setCurrencyNote(eval.currencyNote());
                pd.setRiskViolations(violations);

                summaryAction = chosen.getAction().name()
                        + (chosen.getAction() != ChoiceAction.HOLD ? " (" + chosen.getCapitalPercent() + "% of capital" + (chosen.isStopLoss() ? ", with stop-loss)" : ", WITHOUT stop-loss)") : "");
            } else {
                ChoiceAction action = CoopRiskCalculator.parseAction(request.getAction());
                CoopRiskCalculator.RiskEvaluation eval = CoopRiskCalculator.validateAndCompute(
                        room.getAsset(),
                        room.getTeamCapital(),
                        refPrice,
                        action,
                        request.getCapitalPercent(),
                        request.getStopLossPrice(),
                        request.getTakeProfitPrice(),
                        room.getStrategistPlan()
                );

                String actionFr = switch (action) {
                    case BUY_PERCENT -> "Free buy " + eval.capitalPercent().stripTrailingZeros().toPlainString() + "%";
                    case SHORT_PERCENT -> "Free short sale " + eval.capitalPercent().stripTrailingZeros().toPlainString() + "%";
                    case SELL_ALL -> "Full close";
                    case HOLD -> "Wait / Observe";
                };
                String label = actionFr
                        + (eval.stopLossPrice() != null ? " • SL " + eval.stopLossPrice() : (action == ChoiceAction.BUY_PERCENT || action == ChoiceAction.SHORT_PERCENT ? " • No SL" : ""))
                        + (eval.takeProfitPrice() != null ? " • TP " + eval.takeProfitPrice() : "");

                String safeRationale = sanitize(request.getRationale());
                if (safeRationale.isBlank()) {
                    safeRationale = label;
                }

                pd = new PendingDecision(
                        userId,
                        room.getPlayer1Pseudo(),
                        "FREE_" + action.name(),
                        label,
                        action.name(),
                        eval.capitalPercent(),
                        eval.stopLossPrice() != null,
                        safeRationale
                );
                pd.setFreeStrategy(true);
                pd.setReferencePrice(eval.referencePrice());
                pd.setStopLossPrice(eval.stopLossPrice());
                pd.setTakeProfitPrice(eval.takeProfitPrice());
                pd.setExposedCapitalEur(eval.exposedCapitalEur());
                pd.setPositionUnits(eval.positionUnits());
                pd.setUnitLabel(eval.unitLabel());
                pd.setPotentialLossEur(eval.potentialLossEur());
                pd.setPotentialGainEur(eval.potentialGainEur());
                pd.setRiskPercentOfCapital(eval.riskPercentOfCapital());
                pd.setRiskRewardRatio(eval.riskRewardRatio());
                pd.setCurrencyNote(eval.currencyNote());
                pd.setRiskViolations(eval.riskViolations());
                pd.setReferenceTickIndex(room.getLiveTickIndex());

                summaryAction = label
                        + (eval.riskPercentOfCapital() != null ? " (SL risk: " + eval.riskPercentOfCapital() + "%)" : "");
            }

            room.setPendingDecision(pd);
            room.touch();

            addSystemMessage(room, room.getPlayer1Pseudo() + " (Trader) proposes: " + summaryAction);
            CoopRoomStateDto dto = CoopRoomStateDto.from(room, "DECISION_PROPOSED");
            broadcastRoomDto(room, dto);
            return dto;
        }
    }

    public CoopRoomStateDto approveDecision(Long userId, String comment) {
        TradingRoom room = getActiveRoomOfUser(userId);
        PendingDecision decisionToExecute = null;
        CoopRoomStateDto openedDto = null;
        String safeComment = sanitize(comment);
        synchronized (room) {
            assertInProgress(room);
            if (room.getRoleOf(userId) != PlayerRole.RISK_MANAGER) {
                throw new AccessDeniedException("Only the Risk Manager can do this.");
            }
            if (room.getActivePosition() != null && "OPEN".equals(room.getActivePosition().getStatus())) {
                throw new ConflictException("A position is already open for this step.");
            }
            PendingDecision pd = room.getPendingDecision();
            if (pd == null || !"PROPOSED".equals(pd.getStatus())) {
                throw new BadRequestException("No proposal awaiting approval.");
            }
            if (pd.getExecuted().getAndSet(true)) {
                throw new ConflictException("This decision has already been executed.");
            }
            if (room.getDecisionExecuting().getAndSet(true)) {
                pd.getExecuted().set(false);
                throw new ConflictException("A decision is already being executed.");
            }

            // Vérifier si la proposition libre directionnelle est devenue obsolète avec l'évolution du marché
            String staleReason = checkProposalStaleReason(room, pd);
            if (staleReason != null) {
                pd.setStatus("EXPIRED");
                pd.setRejectionReason(staleReason);
                room.touch();
                addSystemMessage(room, staleReason);
                CoopRoomStateDto expiredDto = CoopRoomStateDto.from(room, "PROPOSAL_EXPIRED");
                broadcastRoomDto(room, expiredDto);
                room.setPendingDecision(null);
                room.getDecisionExecuting().set(false);
                throw new ConflictException(staleReason);
            }

            if (pd.isFreeStrategy() && ("BUY_PERCENT".equals(pd.getAction()) || "SHORT_PERCENT".equals(pd.getAction()))) {
                try {
                    openedDto = openFreeStrategyPosition(room, pd, safeComment);
                } finally {
                    room.getDecisionExecuting().set(false);
                }
            }
            if (openedDto == null) {
                pd.setStatus("APPROVED");
                decisionToExecute = pd;
                broadcastRoomUpdate(room, "DECISION_APPROVED");
            }
        }
        if (openedDto != null) {
            if (room.isDuelRoom() && duelObserver != null) {
                duelObserver.onRoomPresenceChanged(room);
            }
            return openedDto;
        }
        return executeApprovedDecision(room, decisionToExecute, safeComment);
    }

    private CoopRoomStateDto openFreeStrategyPosition(TradingRoom room, PendingDecision pd, String approvalComment) {
        ChoiceAction action = CoopRiskCalculator.parseAction(pd.getAction());
        BigDecimal entryPrice = room.getCurrentPrice() != null ? room.getCurrentPrice() : pd.getReferencePrice();
        CoopRiskCalculator.RiskEvaluation eval = CoopRiskCalculator.validateAndCompute(
                room.getAsset(),
                room.getTeamCapital(),
                entryPrice,
                action,
                pd.getCapitalPercent(),
                pd.getStopLossPrice(),
                pd.getTakeProfitPrice(),
                room.getStrategistPlan()
        );

        pd.setStatus("APPROVED");
        String posId = "POS-" + room.getCurrentStep() + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        ActivePosition pos = new ActivePosition(
                posId,
                room.getCurrentStep(),
                pd.getLabel(),
                action.name(),
                eval.capitalPercent(),
                eval.exposedCapitalEur(),
                eval.positionUnits(),
                eval.unitLabel(),
                entryPrice,
                room.getLiveTickIndex(),
                eval.stopLossPrice(),
                eval.takeProfitPrice(),
                pd.getProposedByPseudo(),
                room.getPlayer2Pseudo(),
                pd.getRationale(),
                approvalComment.isBlank() ? "Approved — position open under live monitoring" : approvalComment,
                eval.riskPercentOfCapital(),
                eval.riskRewardRatio(),
                eval.riskViolations()
        );
        room.setActivePosition(pos);
        room.setPendingDecision(null);
        room.touch();

        addSystemMessage(room, "Position opened @ " + entryPrice + " : " + pd.getLabel()
                + " (live SL/TP monitoring enabled).");
        CoopRoomStateDto dto = CoopRoomStateDto.from(room, "POSITION_OPENED");
        broadcastRoomDto(room, dto);
        return dto;
    }

    public CoopRoomStateDto closeActivePosition(Long userId) {
        TradingRoom room = getActiveRoomOfUser(userId);
        CoopRoomStateDto resultDto;
        boolean completedNow = false;
        synchronized (room) {
            assertInProgress(room);
            PlayerRole role = room.getRoleOf(userId);
            if (role != PlayerRole.TRADER && role != PlayerRole.RISK_MANAGER) {
                throw new AccessDeniedException("Only the Trader or the Risk Manager can close a position at market.");
            }
            ActivePosition pos = room.getActivePosition();
            if (pos == null || !"OPEN".equals(pos.getStatus())) {
                throw new BadRequestException("No open position to close.");
            }
            if (!pos.getClosing().compareAndSet(false, true)) {
                throw new ConflictException("This position is already being closed.");
            }
            MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(room.getScenarioCode())
                    .orElseThrow(() -> new ResourceNotFoundException("Scenario not found"));
            BigDecimal marketPrice = room.getCurrentPrice() != null ? room.getCurrentPrice() : pos.getEntryPrice();
            pos.setStatus("CLOSED_MANUAL");
            pos.setCloseReason("Manual close at market (" + roleDisplayName(role) + ") @ " + marketPrice);
            pos.setExitPrice(marketPrice);
            pos.setClosedAt(Instant.now());
            resultDto = finalizeClosedPosition(room, pos, def);
            completedNow = room.getStatus() == RoomStatus.COMPLETED;
        }
        if (duelObserver != null && room.isDuelRoom()) {
            if (completedNow) {
                duelObserver.onRoomCompleted(room);
            } else {
                duelObserver.onRoomPresenceChanged(room);
            }
        }
        return resultDto;
    }

    @Scheduled(fixedDelay = 2000)
    public void tickLiveRooms() {
        if (!liveTickEnabled) {
            return;
        }
        for (TradingRoom room : rooms.values()) {
            if (room.getStatus() == RoomStatus.IN_PROGRESS && !room.isDuelRoom()) {
                try {
                    advanceRoomTick(room.getRoomId());
                } catch (Exception ex) {
                    log.debug("[CO-OP] Live tick error in room {}: {}", room.getRoomId(), ex.getMessage());
                }
            }
        }
    }

    public CoopRoomStateDto advanceRoomTick(String roomId) {
        TradingRoom room = rooms.get(roomId);
        if (room == null) {
            throw new ResourceNotFoundException("Room not found: " + roomId);
        }
        synchronized (room) {
            if (room.getStatus() != RoomStatus.IN_PROGRESS) {
                return CoopRoomStateDto.from(room, "ROOM_UPDATED");
            }
            MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(room.getScenarioCode())
                    .orElseThrow(() -> new ResourceNotFoundException("Scenario not found"));

            int nextSubTick = room.getStepTickCount() + 1;
            BigDecimal anchor = room.getStepAnchorPrice() != null ? room.getStepAnchorPrice() : def.getBasePrice();
            BigDecimal vol = room.getStepVolatility() != null ? room.getStepVolatility() : def.getTickVolatility();
            BigDecimal nextPrice = PriceEngine.computeLiveStepPrice(room.getSeed(), anchor, vol, room.getCurrentStep(), nextSubTick);

            return applyPriceTickOnLockedRoom(room, def, nextPrice, room.getLiveTickIndex() + 1, nextSubTick, null);
        }
    }

    CoopRoomStateDto applyExternalDuelTick(String roomId, int duelTickIndex, BigDecimal nextPrice, List<BigDecimal> sharedPrices) {
        TradingRoom room = rooms.get(roomId);
        if (room == null) {
            throw new ResourceNotFoundException("Room not found: " + roomId);
        }
        CoopRoomStateDto dto;
        boolean completedNow = false;
        synchronized (room) {
            if (room.getStatus() != RoomStatus.IN_PROGRESS) {
                return CoopRoomStateDto.from(room, "ROOM_UPDATED");
            }
            MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(room.getScenarioCode())
                    .orElseThrow(() -> new ResourceNotFoundException("Scenario not found"));
            dto = applyPriceTickOnLockedRoom(room, def, nextPrice, duelTickIndex, room.getStepTickCount() + 1, sharedPrices);
            completedNow = room.getStatus() == RoomStatus.COMPLETED;
        }
        if (duelObserver != null && room.isDuelRoom()) {
            if (completedNow) {
                duelObserver.onRoomCompleted(room);
            } else {
                duelObserver.onRoomPresenceChanged(room);
            }
        }
        return dto;
    }

    private CoopRoomStateDto applyPriceTickOnLockedRoom(
            TradingRoom room,
            MarketScenarioCatalog.ScenarioDefinition def,
            BigDecimal nextPrice,
            int nextLiveTickIndex,
            int nextSubTick,
            List<BigDecimal> sharedPricesOverride) {

        room.setStepTickCount(nextSubTick);
        room.setLiveTickIndex(nextLiveTickIndex);
        room.setCurrentPrice(nextPrice);
        if (sharedPricesOverride != null) {
            room.setRecentPrices(new ArrayList<>(sharedPricesOverride));
        } else {
            appendLivePrice(room, nextPrice);
        }
        room.touch();

            // 1. Expiration automatique d'une proposition en attente si SL/TP franchi ou dérive > 0,35%
            PendingDecision pending = room.getPendingDecision();
            if (pending != null && "PROPOSED".equals(pending.getStatus())) {
                String staleReason = checkProposalStaleReason(room, pending);
                if (staleReason != null) {
                    pending.setStatus("EXPIRED");
                    pending.setRejectionReason(staleReason);
                    addSystemMessage(room, staleReason);
                    CoopRoomStateDto expDto = CoopRoomStateDto.from(room, "PROPOSAL_EXPIRED");
                    broadcastRoomDto(room, expDto);
                    room.setPendingDecision(null);
                    return expDto;
                }
            }

            // 2. Surveillance de la position ouverte et déclenchement réel sur trajectoire
            ActivePosition pos = room.getActivePosition();
            if (pos != null && "OPEN".equals(pos.getStatus())) {
                ChoiceAction action = CoopRiskCalculator.parseAction(pos.getAction());
                BigDecimal mtmPnl = CoopRiskCalculator.computeDirectionalPnlEur(
                        room.getAsset(), action, pos.getExposedCapitalEur(), pos.getEntryPrice(), nextPrice, null, null);
                pos.setCurrentPrice(nextPrice);
                pos.setUnrealizedPnlEur(mtmPnl);

                String triggerStatus = null;
                BigDecimal triggerExecPrice = null;
                String triggerReason = null;

                BigDecimal sl = pos.getStopLossPrice();
                BigDecimal tp = pos.getTakeProfitPrice();

                if (action == ChoiceAction.BUY_PERCENT) {
                    if (sl != null && nextPrice.compareTo(sl) <= 0) {
                        triggerStatus = "CLOSED_SL";
                        triggerExecPrice = nextPrice; // Ordre Stop exécuté au marché en tenant compte d'un éventuel saut (gap)
                        triggerReason = nextPrice.compareTo(sl) < 0
                                ? "Stop-loss triggered with a price gap: target " + sl + ", executed @ " + nextPrice
                                : "Stop-loss hit exactly @ " + nextPrice;
                    } else if (tp != null && nextPrice.compareTo(tp) >= 0) {
                        triggerStatus = "CLOSED_TP";
                        triggerExecPrice = tp; // Ordre limite TP exécuté au seuil fixé
                        triggerReason = "Take-profit reached @ " + tp + " (tick price " + nextPrice + ")";
                    }
                } else if (action == ChoiceAction.SHORT_PERCENT) {
                    if (sl != null && nextPrice.compareTo(sl) >= 0) {
                        triggerStatus = "CLOSED_SL";
                        triggerExecPrice = nextPrice;
                        triggerReason = nextPrice.compareTo(sl) > 0
                                ? "Stop-loss triggered with a price gap: target " + sl + ", executed @ " + nextPrice
                                : "Stop-loss hit exactly @ " + nextPrice;
                    } else if (tp != null && nextPrice.compareTo(tp) <= 0) {
                        triggerStatus = "CLOSED_TP";
                        triggerExecPrice = tp;
                        triggerReason = "Take-profit reached @ " + tp + " (tick price " + nextPrice + ")";
                    }
                }

                int elapsedPosTicks = Math.max(0, room.getLiveTickIndex() - pos.getEntryTickIndex());
                if (triggerStatus == null && elapsedPosTicks >= MAX_TICKS_PER_STEP) {
                    triggerStatus = "CLOSED_STEP_END";
                    triggerExecPrice = nextPrice;
                    triggerReason = "End of step horizon (" + MAX_TICKS_PER_STEP + " ticks): no SL/TP level reached, position closed @ " + nextPrice;
                }

                if (triggerStatus != null && pos.getClosing().compareAndSet(false, true)) {
                    pos.setStatus(triggerStatus);
                    pos.setExitPrice(triggerExecPrice);
                    pos.setCloseReason(triggerReason);
                    pos.setClosedAt(Instant.now());
                    return finalizeClosedPosition(room, pos, def);
                }

                CoopRoomStateDto posDto = CoopRoomStateDto.from(room, "POSITION_UPDATED");
                broadcastRoomDto(room, posDto);
                return posDto;
            }

            CoopRoomStateDto tickDto = CoopRoomStateDto.from(room, "MARKET_TICK");
            broadcastRoomDto(room, tickDto);
            return tickDto;
    }

    private CoopRoomStateDto finalizeClosedPosition(TradingRoom room, ActivePosition pos, MarketScenarioCatalog.ScenarioDefinition def) {
        int currentStep = room.getCurrentStep();
        MarketScenarioCatalog.StepDefinition step = def.getSteps().stream()
                .filter(s -> s.getIndex() == currentStep)
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Step not found."));

        ChoiceAction action = CoopRiskCalculator.parseAction(pos.getAction());
        BigDecimal currentBal = room.getTeamCapital();
        BigDecimal executedPrice = pos.getExitPrice() != null ? pos.getExitPrice() : room.getCurrentPrice();
        BigDecimal realizedPnl = CoopRiskCalculator.computeDirectionalPnlEur(
                room.getAsset(), action, pos.getExposedCapitalEur(), pos.getEntryPrice(), executedPrice, null, null);
        pos.setRealizedPnlEur(realizedPnl);

        BigDecimal gapSlippage = BigDecimal.ZERO;
        if ("CLOSED_SL".equals(pos.getStatus()) && pos.getStopLossPrice() != null && executedPrice.compareTo(pos.getStopLossPrice()) != 0) {
            BigDecimal theoreticalSlPnl = CoopRiskCalculator.computeDirectionalPnlEur(
                    room.getAsset(), action, pos.getExposedCapitalEur(), pos.getEntryPrice(), pos.getStopLossPrice(), null, null);
            gapSlippage = realizedPnl.subtract(theoreticalSlPnl).setScale(2, RoundingMode.HALF_UP);
        }
        pos.setGapSlippageEur(gapSlippage);

        BigDecimal riskScore = pos.getCapitalPercent();
        boolean hasSl = pos.getStopLossPrice() != null;
        if (!hasSl) {
            riskScore = riskScore.add(BigDecimal.valueOf(25)).min(BigDecimal.valueOf(100));
        }
        List<String> violations = pos.getRiskViolations() != null ? pos.getRiskViolations() : List.of();
        boolean planViolation = violations.stream().anyMatch(v -> v.contains("Strategist Plan"));
        boolean sizeOk = pos.getCapitalPercent().compareTo(BigDecimal.valueOf(25)) <= 0;
        boolean riskSlOk = pos.getRiskPercentOfCapital() == null || pos.getRiskPercentOfCapital().compareTo(new BigDecimal("2.50")) <= 0;
        boolean rrOk = pos.getRiskRewardRatio() == null || pos.getRiskRewardRatio().compareTo(new BigDecimal("1.20")) >= 0;
        boolean ruleMet = hasSl && sizeOk && riskSlOk && rrOk && !planViolation;
        String evaluatedRule = !hasSl ? "NO_STOP_LOSS"
                : (planViolation ? "STRATEGIST_PLAN_BREACH"
                : ((!sizeOk || !riskSlOk) ? "OVER_CONCENTRATION"
                : (!rrOk ? "LOW_RISK_REWARD" : "RISK_PER_TRADE_OK")));

        BigDecimal updatedBalance = currentBal.add(realizedPnl).setScale(4, RoundingMode.HALF_UP).max(BigDecimal.ZERO);
        room.setTeamCapital(updatedBalance);

        BigDecimal simulatedQty = pos.getPositionUnits() != null
                ? pos.getPositionUnits().setScale(8, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(8, RoundingMode.HALF_UP);

        room.getDecisions().add(ScenarioSessionDecision.builder()
                .stepIndex(currentStep)
                .choiceId("FREE_" + action.name())
                .asset(def.getPrimaryAsset() != null ? def.getPrimaryAsset() : "EUR/USD")
                .fees(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                .quantity(simulatedQty)
                .executedPrice(executedPrice)
                .resultPnl(realizedPnl)
                .riskScoreAtDecision(riskScore)
                .ruleMet(ruleMet)
                .decisionTime(LocalDateTime.now())
                .build());

        String gapNote = gapSlippage.signum() != 0 ? " (gap slippage: " + gapSlippage + " €)" : "";
        String outcomeNote = " " + pos.getCloseReason() + gapNote + ".";
        String pnlStr = (realizedPnl.signum() >= 0 ? "+" : "") + realizedPnl.setScale(2, RoundingMode.HALF_UP).toPlainString();
        String capStr = updatedBalance.setScale(2, RoundingMode.HALF_UP).toPlainString();

        String coachExplanation = String.format(Locale.US,
                "Position %s (%s%% exposed) entered @ %s and closed @ %s: realised PnL €%s (capital: €%s).%s",
                pos.getAction(), pos.getCapitalPercent(), pos.getEntryPrice(), executedPrice, pnlStr, capStr, outcomeNote);

        WhatHappenedDto whatHappened = WhatHappenedDto.builder()
                .decisionSummary(pos.getLabel() + " @ " + pos.getEntryPrice())
                .effectSummary("Entry " + pos.getEntryPrice() + " → Exit " + executedPrice + " • Capital impact: " + pnlStr + " €." + outcomeNote)
                .issueIdentified(ruleMet ? "Parameters in line with the risk rules, with a disciplined exit."
                        : ("NO_STOP_LOSS".equals(evaluatedRule) ? "Position opened without a stop-loss." : "Exposure or SL risk above the recommended thresholds."))
                .whatToWatch("Live tracking (Batch 2): the close results from the PriceEngine's tick-by-tick path.")
                .build();

        String decisionId = "DEC-" + currentStep + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        List<BigDecimal> snapshotPrices = room.getRecentPrices() != null ? List.copyOf(room.getRecentPrices()) : List.of(executedPrice);

        DecisionFeedbackDto feedbackDto = DecisionFeedbackDto.builder()
                .decisionId(decisionId)
                .stepIndex(currentStep)
                .choiceId("FREE_" + action.name())
                .choiceLabel(pos.getLabel())
                .action(action.name())
                .capitalPercent(pos.getCapitalPercent())
                .stopLoss(hasSl)
                .capitalBefore(currentBal)
                .currentBalance(updatedBalance)
                .priceBefore(pos.getEntryPrice())
                .executedPrice(executedPrice)
                .recentPrices(snapshotPrices)
                .stepSituation(step.getSituation())
                .traderPseudo(pos.getProposedByPseudo())
                .traderRationale(pos.getTraderRationale())
                .riskManagerPseudo(pos.getApprovedByPseudo())
                .riskManagerComment(pos.getRiskManagerComment())
                .stepPnl(realizedPnl)
                .ruleMet(ruleMet)
                .evaluatedRule(evaluatedRule)
                .verdictMessage(ruleMet ? "Live execution in line with the risk plan." : "Point of attention detected (" + evaluatedRule + ").")
                .explanation(pos.getCloseReason())
                .coachExplanation(coachExplanation)
                .whatHappened(whatHappened)
                .learnedConcept(!hasSl ? "Stop-Loss & Protection" : "Live Execution & Position Management")
                .learnedConceptDetail("Server ticks continuously check your stop-loss and take-profit between opening and closing.")
                .riskScoreAtDecision(riskScore)
                .build();

        room.setLastDecisionFeedback(feedbackDto);
        room.getDecisionHistory().add(DecisionHistoryItemDto.builder()
                .decisionId(decisionId)
                .stepIndex(currentStep)
                .choiceId("FREE_" + action.name())
                .label(pos.getLabel())
                .action(action.name())
                .traderRationale(pos.getTraderRationale())
                .riskManagerDecision(pos.getStatus() + " (" + pnlStr + " €)")
                .executedPrice(executedPrice)
                .stepPnl(realizedPnl)
                .ruleMet(ruleMet)
                .explanation(pos.getCloseReason())
                .replaySnapshot(feedbackDto)
                .build());

        room.setActivePosition(null);

        boolean isLastStep = currentStep >= def.getSteps().size() || updatedBalance.compareTo(BigDecimal.ZERO) <= 0;
        if (isLastStep) {
            ScenarioScoringEngine.ScoringResult sr = ScenarioScoringEngine.compute(
                    def, room.getDecisions(), room.getInitialCapital(), updatedBalance);
            room.setScoringResult(sr);
            room.setStatus(RoomStatus.COMPLETED);
            room.setCurrentDrawdownPercent(sr.getMaxDrawdownPercent());
            room.touch();
            addSystemMessage(room, "Position closed (" + pnlStr + " €). Mission complete! Score: " + sr.getFinalScore() + "/100");
            CoopRoomStateDto doneDto = CoopRoomStateDto.from(room, "GAME_COMPLETED");
            broadcastRoomDto(room, doneDto);
            return doneDto;
        } else {
            int nextStep = currentStep + 1;
            loadStepState(room, def, nextStep);
            room.touch();
            addSystemMessage(room, pos.getCloseReason() + " (PnL: " + pnlStr + " €). Step " + nextStep + "/" + def.getSteps().size());
            CoopRoomStateDto closedDto = CoopRoomStateDto.from(room, "POSITION_CLOSED");
            broadcastRoomDto(room, closedDto);
            broadcastScenarioUpdate(room);
            return closedDto;
        }
    }

    private String checkProposalStaleReason(TradingRoom room, PendingDecision pd) {
        if (pd == null || !pd.isFreeStrategy()) return null;
        if (!"BUY_PERCENT".equals(pd.getAction()) && !"SHORT_PERCENT".equals(pd.getAction())) return null;
        BigDecimal curr = room.getCurrentPrice();
        BigDecimal ref = pd.getReferencePrice();
        if (curr == null || ref == null || ref.compareTo(BigDecimal.ZERO) <= 0) return null;

        if ("BUY_PERCENT".equals(pd.getAction())) {
            if (pd.getStopLossPrice() != null && curr.compareTo(pd.getStopLossPrice()) <= 0) {
                return "Proposal expired: the market (" + curr + ") has already hit your stop-loss (" + pd.getStopLossPrice() + ").";
            }
            if (pd.getTakeProfitPrice() != null && curr.compareTo(pd.getTakeProfitPrice()) >= 0) {
                return "Proposal expired: the market (" + curr + ") has already passed your take-profit (" + pd.getTakeProfitPrice() + ").";
            }
        } else {
            if (pd.getStopLossPrice() != null && curr.compareTo(pd.getStopLossPrice()) >= 0) {
                return "Proposal expired: the market (" + curr + ") has already hit your stop-loss (" + pd.getStopLossPrice() + ").";
            }
            if (pd.getTakeProfitPrice() != null && curr.compareTo(pd.getTakeProfitPrice()) <= 0) {
                return "Proposal expired: the market (" + curr + ") has already passed your take-profit (" + pd.getTakeProfitPrice() + ").";
            }
        }

        BigDecimal drift = curr.subtract(ref).abs().divide(ref, 6, RoundingMode.HALF_UP);
        if (drift.compareTo(MAX_PROPOSAL_DRIFT_RATIO) > 0) {
            return "Proposal expired: the price has drifted by more than 0.60% (" + ref + " → " + curr + "). Refresh your order.";
        }
        return null;
    }

    private void appendLivePrice(TradingRoom room, BigDecimal price) {
        List<BigDecimal> list = room.getRecentPrices();
        if (list == null) {
            list = new ArrayList<>();
            room.setRecentPrices(list);
        }
        list.add(price);
        while (list.size() > MAX_LIVE_PRICE_HISTORY) {
            list.remove(0);
        }
    }

    public CoopRoomStateDto rejectDecision(Long userId, String reason) {
        TradingRoom room = getActiveRoomOfUser(userId);
        synchronized (room) {
            assertInProgress(room);
            if (room.getRoleOf(userId) != PlayerRole.RISK_MANAGER) {
                throw new AccessDeniedException("Only the Risk Manager can do this.");
            }
            PendingDecision pd = room.getPendingDecision();
            if (pd == null || !"PROPOSED".equals(pd.getStatus())) {
                throw new BadRequestException("No pending proposal to reject.");
            }
            String safeReason = sanitize(reason);
            if (safeReason.isBlank()) {
                safeReason = "Risk deemed excessive by the Risk Manager.";
            }
            pd.setStatus("REJECTED");
            pd.setRejectionReason(safeReason);
            room.touch();

            addSystemMessage(room, room.getPlayer2Pseudo() + " (Risk Manager) rejected the proposal: " + safeReason);
            CoopRoomStateDto dto = CoopRoomStateDto.from(room, "DECISION_REJECTED");
            broadcastRoomDto(room, dto);
            // Réinitialiser la proposition après diffusion du motif pour permettre une nouvelle soumission
            room.setPendingDecision(null);
            return dto;
        }
    }

    private CoopRoomStateDto executeApprovedDecision(TradingRoom room, PendingDecision pd, String approvalComment) {
        CoopRoomStateDto resultDto;
        boolean completedNow = false;
        try {
            synchronized (room) {
                MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(room.getScenarioCode())
                        .orElseThrow(() -> new ResourceNotFoundException("Scenario not found"));
                int currentStep = room.getCurrentStep();
                MarketScenarioCatalog.StepDefinition step = def.getSteps().stream()
                        .filter(s -> s.getIndex() == currentStep)
                        .findFirst()
                        .orElseThrow(() -> new BadRequestException("Step not found."));
                BigDecimal priceBefore = room.getCurrentPrice() != null
                        ? room.getCurrentPrice()
                        : PriceEngine.computeTickPrice(room.getSeed(), def.getBasePrice(), def.getTickVolatility(), Math.max(0, currentStep - 1));
                BigDecimal currentBal = room.getTeamCapital();

                BigDecimal executedPrice;
                List<BigDecimal> stepTicks;
                BigDecimal stepPnl = BigDecimal.ZERO;
                BigDecimal riskScore = BigDecimal.ZERO;
                BigDecimal exposureAmount = BigDecimal.ZERO;
                String choiceIdRecord;
                String choiceLabelRecord;
                String actionNameRecord;
                BigDecimal capPctRecord;
                boolean stopLossRecord;
                boolean ruleMetRecord;
                String evaluatedRuleRecord;
                String explanationRecord;
                String coachExplanation;
                WhatHappenedDto whatHappened;
                String learnedConcept;
                String learnedConceptDetail;

                if (pd.isFreeStrategy()) {
                    ChoiceAction freeAction = CoopRiskCalculator.parseAction(pd.getAction());
                    executedPrice = PriceEngine.computeTickPrice(room.getSeed(), def.getBasePrice(), def.getTickVolatility(), currentStep + 1);
                    stepTicks = PriceEngine.generateRecentTicks(room.getSeed(), def.getBasePrice(), def.getTickVolatility(), currentStep + 1, 6);
                    exposureAmount = pd.getExposedCapitalEur() != null ? pd.getExposedCapitalEur() : BigDecimal.ZERO;
                    capPctRecord = pd.getCapitalPercent() != null ? pd.getCapitalPercent() : BigDecimal.ZERO;
                    stopLossRecord = pd.isStopLoss();
                    choiceIdRecord = pd.getChoiceId();
                    choiceLabelRecord = pd.getLabel();
                    actionNameRecord = freeAction.name();

                    if (freeAction == ChoiceAction.HOLD || freeAction == ChoiceAction.SELL_ALL) {
                        stepPnl = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
                        riskScore = freeAction == ChoiceAction.HOLD ? BigDecimal.valueOf(5) : BigDecimal.valueOf(10);
                        ruleMetRecord = true;
                        evaluatedRuleRecord = freeAction == ChoiceAction.HOLD ? "GOOD_PATIENCE" : "RISK_PER_TRADE_OK";
                    } else {
                        stepPnl = CoopRiskCalculator.computeDirectionalPnlEur(
                                room.getAsset(),
                                freeAction,
                                exposureAmount,
                                priceBefore,
                                executedPrice,
                                pd.getStopLossPrice(),
                                pd.getTakeProfitPrice()
                        );
                        riskScore = capPctRecord;
                        if (!stopLossRecord) {
                            riskScore = riskScore.add(BigDecimal.valueOf(25)).min(BigDecimal.valueOf(100));
                        }
                        List<String> violations = pd.getRiskViolations() != null ? pd.getRiskViolations() : List.of();
                        boolean planViolation = violations.stream().anyMatch(v -> v.contains("Strategist Plan"));
                        boolean hasSl = pd.getStopLossPrice() != null;
                        boolean sizeOk = capPctRecord.compareTo(BigDecimal.valueOf(25)) <= 0;
                        boolean riskSlOk = pd.getRiskPercentOfCapital() == null || pd.getRiskPercentOfCapital().compareTo(new BigDecimal("2.50")) <= 0;
                        boolean rrOk = pd.getRiskRewardRatio() == null || pd.getRiskRewardRatio().compareTo(new BigDecimal("1.20")) >= 0;
                        ruleMetRecord = hasSl && sizeOk && riskSlOk && rrOk && !planViolation;
                        if (!hasSl) {
                            evaluatedRuleRecord = "NO_STOP_LOSS";
                        } else if (!sizeOk || !riskSlOk) {
                            evaluatedRuleRecord = "OVER_CONCENTRATION";
                        } else {
                            evaluatedRuleRecord = "RISK_PER_TRADE_OK";
                        }
                    }

                    String slOutcomeNote = "";
                    if (pd.getStopLossPrice() != null && ((freeAction == ChoiceAction.BUY_PERCENT && executedPrice.compareTo(pd.getStopLossPrice()) <= 0)
                            || (freeAction == ChoiceAction.SHORT_PERCENT && executedPrice.compareTo(pd.getStopLossPrice()) >= 0))) {
                        slOutcomeNote = " The stop-loss (" + pd.getStopLossPrice() + ") capped the loss on this tick.";
                    } else if (pd.getTakeProfitPrice() != null && ((freeAction == ChoiceAction.BUY_PERCENT && executedPrice.compareTo(pd.getTakeProfitPrice()) >= 0)
                            || (freeAction == ChoiceAction.SHORT_PERCENT && executedPrice.compareTo(pd.getTakeProfitPrice()) <= 0))) {
                        slOutcomeNote = " The take-profit target (" + pd.getTakeProfitPrice() + ") was reached on this tick.";
                    }

                    explanationRecord = "Free strategy executed on the actual server tick move (" + priceBefore + " → " + executedPrice + ")." + slOutcomeNote;
                    BigDecimal nextBalPreview = currentBal.add(stepPnl).setScale(4, RoundingMode.HALF_UP).max(BigDecimal.ZERO);
                    coachExplanation = buildFreeCoachExplanation(pd, priceBefore, executedPrice, stepPnl, nextBalPreview, slOutcomeNote);
                    whatHappened = buildFreeWhatHappened(pd, stepPnl, ruleMetRecord, evaluatedRuleRecord, priceBefore, executedPrice, slOutcomeNote);
                    learnedConcept = !stopLossRecord && (freeAction == ChoiceAction.BUY_PERCENT || freeAction == ChoiceAction.SHORT_PERCENT)
                            ? "Stop-Loss & Protection"
                            : "Risk Management & R:R Ratio";
                    learnedConceptDetail = "In a free strategy, the percentage of capital committed sets the position size, while the distance to the stop-loss sets the % of capital actually at risk.";
                } else {
                    MarketScenarioCatalog.ChoiceDefinition chosen = step.getChoices().stream()
                            .filter(c -> c.getId().equalsIgnoreCase(pd.getChoiceId()))
                            .findFirst()
                            .orElseThrow(() -> new BadRequestException("Choice not found."));

                    executedPrice = PriceEngine.computeTickPrice(room.getSeed(), def.getBasePrice(), def.getTickVolatility(), currentStep);
                    stepTicks = PriceEngine.generateRecentTicks(room.getSeed(), def.getBasePrice(), def.getTickVolatility(), currentStep, 6);
                    choiceIdRecord = chosen.getId();
                    choiceLabelRecord = chosen.getLabel();
                    actionNameRecord = chosen.getAction().name();
                    capPctRecord = chosen.getCapitalPercent();
                    stopLossRecord = chosen.isStopLoss();
                    ruleMetRecord = chosen.isRuleMet();
                    evaluatedRuleRecord = chosen.getEvaluatedRule().name();
                    explanationRecord = chosen.getExplanation();

                    if (chosen.getAction() == ChoiceAction.BUY_PERCENT || chosen.getAction() == ChoiceAction.SHORT_PERCENT) {
                        BigDecimal allocRate = chosen.getCapitalPercent().divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
                        BigDecimal allocated = currentBal.multiply(allocRate);
                        exposureAmount = allocated;
                        riskScore = chosen.getCapitalPercent();
                        if (!chosen.isStopLoss()) {
                            riskScore = riskScore.add(BigDecimal.valueOf(25)).min(BigDecimal.valueOf(100));
                        }
                        if (chosen.isRuleMet()) {
                            stepPnl = allocated.multiply(new BigDecimal("0.0250")).setScale(4, RoundingMode.HALF_UP);
                        } else {
                            BigDecimal lossRate = chosen.isStopLoss() ? new BigDecimal("0.0150") : new BigDecimal("0.0800");
                            stepPnl = allocated.multiply(lossRate).negate().setScale(4, RoundingMode.HALF_UP);
                        }
                    } else if (chosen.getAction() == ChoiceAction.SELL_ALL) {
                        exposureAmount = currentBal;
                        if (chosen.isRuleMet()) {
                            stepPnl = currentBal.multiply(new BigDecimal("0.0150")).setScale(4, RoundingMode.HALF_UP);
                            riskScore = BigDecimal.valueOf(10);
                        } else {
                            stepPnl = currentBal.multiply(new BigDecimal("0.0300")).negate().setScale(4, RoundingMode.HALF_UP);
                            riskScore = BigDecimal.valueOf(50);
                        }
                    } else {
                        riskScore = chosen.isRuleMet() ? BigDecimal.valueOf(5) : BigDecimal.valueOf(40);
                    }

                    BigDecimal nextBalPreview = currentBal.add(stepPnl).setScale(4, RoundingMode.HALF_UP).max(BigDecimal.ZERO);
                    coachExplanation = buildBenevolentCoachExplanation(chosen, stepPnl, currentBal, nextBalPreview);
                    whatHappened = buildWhatHappened(chosen, stepPnl);
                    learnedConcept = resolveLearnedConcept(chosen);
                    learnedConceptDetail = resolveLearnedConceptDetail(chosen);
                }

                BigDecimal simulatedQty = pd.isFreeStrategy() && pd.getPositionUnits() != null
                        ? pd.getPositionUnits().setScale(8, RoundingMode.HALF_UP)
                        : (executedPrice.signum() > 0
                                ? exposureAmount.divide(executedPrice, 8, RoundingMode.HALF_UP)
                                : BigDecimal.ZERO.setScale(8, RoundingMode.HALF_UP));

                BigDecimal updatedBalance = currentBal.add(stepPnl).setScale(4, RoundingMode.HALF_UP).max(BigDecimal.ZERO);
                room.setTeamCapital(updatedBalance);

                ScenarioSessionDecision decisionRecord = ScenarioSessionDecision.builder()
                        .stepIndex(currentStep)
                        .choiceId(choiceIdRecord)
                        .asset(def.getPrimaryAsset() != null ? def.getPrimaryAsset() : "EUR/USD")
                        .fees(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                        .quantity(simulatedQty)
                        .executedPrice(executedPrice)
                        .resultPnl(stepPnl)
                        .riskScoreAtDecision(riskScore)
                        .ruleMet(ruleMetRecord)
                        .decisionTime(LocalDateTime.now())
                        .build();
                room.getDecisions().add(decisionRecord);

                String verdictMsg = ruleMetRecord
                        ? "Decision in line with the trading plan and the risk rules."
                        : "Learning point detected (" + evaluatedRuleRecord + ").";

                String decisionId = "DEC-" + currentStep + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

                DecisionFeedbackDto feedbackDto = DecisionFeedbackDto.builder()
                        .decisionId(decisionId)
                        .stepIndex(currentStep)
                        .choiceId(choiceIdRecord)
                        .choiceLabel(choiceLabelRecord)
                        .action(actionNameRecord)
                        .capitalPercent(capPctRecord)
                        .stopLoss(stopLossRecord)
                        .capitalBefore(currentBal)
                        .currentBalance(updatedBalance)
                        .priceBefore(priceBefore)
                        .executedPrice(executedPrice)
                        .recentPrices(stepTicks)
                        .stepSituation(step.getSituation())
                        .traderPseudo(room.getPlayer1Pseudo())
                        .traderRationale(pd.getRationale())
                        .riskManagerPseudo(room.getPlayer2Pseudo())
                        .riskManagerComment(approvalComment.isBlank() ? "Approved for execution" : approvalComment)
                        .stepPnl(stepPnl)
                        .ruleMet(ruleMetRecord)
                        .evaluatedRule(evaluatedRuleRecord)
                        .verdictMessage(verdictMsg)
                        .explanation(explanationRecord)
                        .coachExplanation(coachExplanation)
                        .whatHappened(whatHappened)
                        .learnedConcept(learnedConcept)
                        .learnedConceptDetail(learnedConceptDetail)
                        .riskScoreAtDecision(riskScore)
                        .build();

                room.setLastDecisionFeedback(feedbackDto);

                room.getDecisionHistory().add(DecisionHistoryItemDto.builder()
                        .decisionId(decisionId)
                        .stepIndex(currentStep)
                        .choiceId(choiceIdRecord)
                        .label(choiceLabelRecord)
                        .action(actionNameRecord)
                        .traderRationale(pd.getRationale())
                        .riskManagerDecision("Approved" + (approvalComment.isBlank() ? "" : ": " + approvalComment))
                        .executedPrice(executedPrice)
                        .stepPnl(stepPnl)
                        .ruleMet(ruleMetRecord)
                        .explanation(explanationRecord)
                        .replaySnapshot(feedbackDto)
                        .build());

                room.setPendingDecision(null);

                boolean isLastStep = currentStep >= def.getSteps().size() || updatedBalance.compareTo(BigDecimal.ZERO) <= 0;
                if (isLastStep) {
                    ScenarioScoringEngine.ScoringResult sr = ScenarioScoringEngine.compute(
                            def,
                            room.getDecisions(),
                            room.getInitialCapital(),
                            updatedBalance
                    );
                    room.setScoringResult(sr);
                    room.setStatus(RoomStatus.COMPLETED);
                    room.setCurrentDrawdownPercent(sr.getMaxDrawdownPercent());
                    room.touch();

                    addSystemMessage(room, "Mission complete! Team score: " + sr.getFinalScore() + "/100 (" + (sr.isPassed() ? "PASSED" : "SKILL TO STRENGTHEN") + ")");
                    CoopRoomStateDto dto = CoopRoomStateDto.from(room, "GAME_COMPLETED");
                    broadcastRoomDto(room, dto);
                    resultDto = dto;
                    completedNow = true;
                } else {
                    int nextStep = currentStep + 1;
                    loadStepState(room, def, nextStep);
                    room.touch();

                    addSystemMessage(room, "Decision approved and executed (step PnL: " + stepPnl + " €). Moving to step " + nextStep + "/" + def.getSteps().size());
                    CoopRoomStateDto dto = CoopRoomStateDto.from(room, "DECISION_EXECUTED");
                    broadcastRoomDto(room, dto);
                    broadcastScenarioUpdate(room);
                    resultDto = dto;
                }
            }
        } finally {
            room.getDecisionExecuting().set(false);
        }
        if (room.isDuelRoom() && duelObserver != null) {
            if (completedNow) {
                duelObserver.onRoomCompleted(room);
            } else {
                duelObserver.onRoomPresenceChanged(room);
            }
        }
        return resultDto;
    }

    // ==================== CHAT ====================

    public ChatMessageDto sendChatMessage(Long userId, String content) {
        TradingRoom room = getActiveRoomOfUser(userId);
        RoomSeat seat = room.findSeatByUserId(userId)
                .orElseThrow(() -> new AccessDeniedException("You are not a member of this room."));

        Instant now = Instant.now();
        Instant last = lastChatByUser.get(userId);
        if (last != null && now.toEpochMilli() - last.toEpochMilli() < CHAT_RATE_LIMIT_MS) {
            throw new BadRequestException("Please wait a moment before sending another message.");
        }
        lastChatByUser.put(userId, now);

        String safeContent = sanitize(content);
        if (safeContent.isBlank()) {
            throw new BadRequestException("The message cannot be empty.");
        }
        if (safeContent.length() > MAX_MSG_LENGTH) {
            safeContent = safeContent.substring(0, MAX_MSG_LENGTH);
        }

        ChatMessage msg = new ChatMessage(userId, seat.getPseudo(), safeContent, false);

        synchronized (room.getChatHistory()) {
            if (room.getChatHistory().size() >= MAX_CHAT_MESSAGES) {
                room.getChatHistory().remove(0);
            }
            room.getChatHistory().add(msg);
        }
        room.touch();

        ChatMessageDto dto = ChatMessageDto.builder()
                .senderUserId(msg.getSenderUserId())
                .senderPseudo(msg.getSenderPseudo())
                .content(msg.getContent())
                .sentAt(msg.getSentAt())
                .systemMessage(false)
                .build();

        messagingTemplate.convertAndSend("/topic/room/" + room.getRoomId() + "/chat", dto);
        return dto;
    }

    private void addSystemMessage(TradingRoom room, String content) {
        ChatMessage msg = new ChatMessage(null, "SYSTEM", content, true);
        synchronized (room.getChatHistory()) {
            if (room.getChatHistory().size() >= MAX_CHAT_MESSAGES) {
                room.getChatHistory().remove(0);
            }
            room.getChatHistory().add(msg);
        }
        ChatMessageDto dto = ChatMessageDto.builder()
                .senderUserId(null)
                .senderPseudo("SYSTEM")
                .content(msg.getContent())
                .sentAt(msg.getSentAt())
                .systemMessage(true)
                .build();
        messagingTemplate.convertAndSend("/topic/room/" + room.getRoomId() + "/chat", dto);
    }

    // ==================== LEAVE & CONNECTION PRESENCE ====================

    public void leaveRoom(Long userId) {
        String roomId = userActiveRoom.remove(userId);
        if (roomId == null) return;
        TradingRoom room = rooms.get(roomId);
        if (room == null) return;

        boolean abandonedInProgress = false;
        boolean presenceChanged = false;
        String leavingPseudo = "A participant";

        synchronized (room) {
            RoomSeat leavingSeat = room.findSeatByUserId(userId).orElse(null);
            leavingPseudo = leavingSeat != null && leavingSeat.getPseudo() != null ? leavingSeat.getPseudo() : "A participant";
            if (room.getStatus() == RoomStatus.IN_PROGRESS) {
                abandonedInProgress = true;
                room.setStatus(RoomStatus.CANCELLED);
                room.setActivePosition(null);
                addSystemMessage(room, leavingPseudo + " left the game. The session has been cancelled.");
                broadcastRoomUpdate(room, "GAME_CANCELLED");
                cleanupRoomMapping(room);
            } else if (room.getStatus() == RoomStatus.COMPLETED) {
                if (leavingSeat != null) leavingSeat.setConnected(false);
                boolean anyConnected = room.getSeats().stream().anyMatch(s -> s.getUserId() != null && s.isConnected());
                if (!anyConnected) {
                    cleanupRoomMapping(room);
                }
            } else if (room.isDuelRoom() && leavingSeat != null) {
                leavingSeat.setUserId(null);
                leavingSeat.setPseudo(null);
                leavingSeat.setReady(false);
                leavingSeat.setConnected(false);
                room.resetAllReadiness();
                room.setStatus(RoomStatus.WAITING);
                presenceChanged = true;
                addSystemMessage(room, leavingPseudo + " left the Duel lobby.");
                broadcastRoomUpdate(room, "PLAYER_LEFT");
            } else {
                if (userId.equals(room.getPlayer1Id())) {
                    room.setStatus(RoomStatus.CANCELLED);
                    addSystemMessage(room, leavingPseudo + " (host) closed the room.");
                    broadcastRoomUpdate(room, "GAME_CANCELLED");
                    cleanupRoomMapping(room);
                } else if (leavingSeat != null) {
                    leavingSeat.setUserId(null);
                    leavingSeat.setPseudo(null);
                    leavingSeat.setReady(false);
                    leavingSeat.setConnected(false);
                    room.resetAllReadiness();
                    room.setStatus(RoomStatus.WAITING);
                    addSystemMessage(room, leavingPseudo + " left the lobby.");
                    broadcastRoomUpdate(room, "PLAYER_LEFT");
                }
            }
        }
        if (room.isDuelRoom() && duelObserver != null) {
            if (abandonedInProgress) {
                duelObserver.onUserAbandonedInProgressRoom(room, userId, leavingPseudo);
            } else if (presenceChanged) {
                duelObserver.onRoomPresenceChanged(room);
            }
        }
        log.info("[CO-OP] userId={} left room {}", userId, roomId);
    }

    public void markConnected(Long userId, boolean connected) {
        String roomId = userActiveRoom.get(userId);
        if (roomId == null) return;
        TradingRoom room = rooms.get(roomId);
        if (room == null || room.getStatus() == RoomStatus.CANCELLED || room.getStatus() == RoomStatus.COMPLETED) return;

        boolean updated = false;
        synchronized (room) {
            Optional<RoomSeat> seatOpt = room.findSeatByUserId(userId);
            if (seatOpt.isEmpty()) return;
            seatOpt.get().setConnected(connected);
            room.touch();
            updated = true;
            broadcastRoomUpdate(room, connected ? "PLAYER_CONNECTED" : "PLAYER_DISCONNECTED");
        }
        if (updated && room.isDuelRoom() && duelObserver != null) {
            duelObserver.onRoomPresenceChanged(room);
        }
    }

    // ==================== SUPPORT INTERNE DUEL 2V2 (CO-OP LOT 3) ====================

    TradingRoom createDuelTeamRoom(
            User firstMemberOrNull,
            MarketScenarioCatalog.ScenarioDefinition def,
            long sharedSeed,
            String duelId,
            String duelTeam,
            BigDecimal openingPrice,
            List<BigDecimal> initialPrices) {
        String roomId = generateRoomId();
        String inviteCode = generateUniqueInviteCode();
        Long creatorId = firstMemberOrNull != null ? firstMemberOrNull.getId() : null;
        String creatorPseudo = firstMemberOrNull != null ? formatPseudo(firstMemberOrNull) : null;

        TradingRoom room = new TradingRoom(roomId, inviteCode, creatorId, creatorPseudo, sharedSeed, RoomMode.DUO);
        room.setDuelId(duelId);
        room.setDuelTeam(duelTeam);
        room.setScenarioCode(def.getCode());
        room.setMissionName(def.getTitle());
        room.setAsset(def.getPrimaryAsset());
        room.setInitialCapital(def.getInitialCapital());
        room.setTeamCapital(def.getInitialCapital());
        room.setTotalSteps(def.getSteps() != null ? def.getSteps().size() : 0);
        room.setCurrentPrice(openingPrice);
        room.setStepAnchorPrice(openingPrice);
        room.setStepVolatility(def.getTickVolatility());
        room.setRecentPrices(new ArrayList<>(initialPrices));
        if (firstMemberOrNull != null) {
            room.setPlayer1Connected(true);
            userActiveRoom.put(firstMemberOrNull.getId(), roomId);
        }
        rooms.put(roomId, room);
        codeToRoom.put(inviteCode, roomId);
        return room;
    }

    TradingRoom joinDuelTeamRoom(User user, String roomId) {
        TradingRoom room = rooms.get(roomId);
        if (room == null) throw new ResourceNotFoundException("Team room not found: " + roomId);
        synchronized (room) {
            Optional<RoomSeat> existing = room.findSeatByUserId(user.getId());
            if (existing.isPresent()) {
                existing.get().setConnected(true);
                room.touch();
                broadcastRoomUpdate(room, "PLAYER_CONNECTED");
                return room;
            }
            RoomSeat empty = room.findFirstEmptySeat()
                    .orElseThrow(() -> new ConflictException("Team " + room.getDuelTeam() + " is already full (2/2)."));
            String pseudo = formatPseudo(user);
            empty.setUserId(user.getId());
            empty.setPseudo(pseudo);
            empty.setConnected(true);
            empty.setReady(false);
            room.setStatus(room.isFull() ? RoomStatus.READY : RoomStatus.WAITING);
            room.touch();
            userActiveRoom.put(user.getId(), roomId);
            addSystemMessage(room, pseudo + " joined Team " + room.getDuelTeam() + " (" + roleDisplayName(empty.getRole()) + ").");
            broadcastRoomUpdate(room, "PLAYER_JOINED");
            return room;
        }
    }

    void startDuelTeamRoom(String roomId, MarketScenarioCatalog.ScenarioDefinition def, BigDecimal openingPrice, List<BigDecimal> initialPrices) {
        TradingRoom room = rooms.get(roomId);
        if (room == null) return;
        synchronized (room) {
            room.setStatus(RoomStatus.IN_PROGRESS);
            room.setCurrentStep(1);
            room.setTotalSteps(def.getSteps().size());
            room.setTeamCapital(def.getInitialCapital());
            room.setInitialCapital(def.getInitialCapital());
            room.setLiveTickIndex(0);
            room.setActivePosition(null);
            room.setCurrentPrice(openingPrice);
            room.setStepAnchorPrice(openingPrice);
            room.setRecentPrices(new ArrayList<>(initialPrices));
            loadStepState(room, def, 1);
            room.touch();
            addSystemMessage(room, "2v2 Duel started! Free strategy enabled — Step 1/" + def.getSteps().size());
            broadcastRoomUpdate(room, "GAME_STARTED");
            broadcastScenarioUpdate(room);
        }
    }

    void forceFinishDuelRoom(String roomId, String message, boolean cancelRoom) {
        TradingRoom room = rooms.get(roomId);
        if (room == null) return;
        synchronized (room) {
            if (room.getStatus() == RoomStatus.COMPLETED || room.getStatus() == RoomStatus.CANCELLED) {
                return;
            }
            room.setActivePosition(null);
            room.setPendingDecision(null);
            if (cancelRoom) {
                room.setStatus(RoomStatus.CANCELLED);
                addSystemMessage(room, message);
                broadcastRoomUpdate(room, "GAME_CANCELLED");
                cleanupRoomMapping(room);
            } else {
                MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(room.getScenarioCode()).orElse(null);
                if (def != null) {
                    ScenarioScoringEngine.ScoringResult sr = ScenarioScoringEngine.compute(
                            def, room.getDecisions(), room.getInitialCapital(), room.getTeamCapital());
                    room.setScoringResult(sr);
                }
                room.setStatus(RoomStatus.COMPLETED);
                addSystemMessage(room, message);
                broadcastRoomUpdate(room, "GAME_COMPLETED");
            }
        }
    }

    void cleanupDuelTeamRoom(String roomId) {
        TradingRoom room = rooms.get(roomId);
        if (room != null) {
            synchronized (room) {
                room.setStatus(RoomStatus.CANCELLED);
                cleanupRoomMapping(room);
            }
        }
    }

    TradingRoom getRoomById(String roomId) {
        return roomId != null ? rooms.get(roomId) : null;
    }

    // ==================== QUERIES & AUTHORIZATION ====================

    public Optional<TradingRoom> findActiveRoomForUser(Long userId) {
        String roomId = userActiveRoom.get(userId);
        if (roomId == null) return Optional.empty();
        TradingRoom room = rooms.get(roomId);
        if (room == null || room.getStatus() == RoomStatus.CANCELLED) {
            userActiveRoom.remove(userId);
            return Optional.empty();
        }
        return Optional.of(room);
    }

    public TradingRoom getActiveRoomOfUser(Long userId) {
        return findActiveRoomForUser(userId)
                .orElseThrow(() -> new ResourceNotFoundException("You are not in any active CO-OP room."));
    }

    public boolean isUserMemberOfRoom(Long userId, String roomId) {
        if (userId == null || roomId == null) return false;
        TradingRoom room = rooms.get(roomId);
        return room != null && room.isMember(userId);
    }

    // ==================== BROADCASTS ====================

    private void broadcastRoomUpdate(TradingRoom room, String eventType) {
        CoopRoomStateDto dto = CoopRoomStateDto.from(room, eventType);
        broadcastRoomDto(room, dto);
    }

    private void broadcastRoomDto(TradingRoom room, CoopRoomStateDto dto) {
        messagingTemplate.convertAndSend("/topic/room/" + room.getRoomId(), dto);
    }

    private void broadcastScenarioUpdate(TradingRoom room) {
        CoopRoomStateDto dto = CoopRoomStateDto.from(room, "SCENARIO_UPDATED");
        messagingTemplate.convertAndSend("/topic/room/" + room.getRoomId() + "/scenario", dto);
    }

    // ==================== CLEANUP ====================

    private void cleanupRoomMapping(TradingRoom room) {
        codeToRoom.remove(room.getInviteCode());
        for (RoomSeat seat : room.getSeats()) {
            if (seat.getUserId() != null) {
                userActiveRoom.remove(seat.getUserId(), room.getRoomId());
            }
        }
        rooms.remove(room.getRoomId());
    }

    private String roleDisplayName(PlayerRole role) {
        return switch (role) {
            case TRADER -> "Trader";
            case RISK_MANAGER -> "Risk Manager";
            case ANALYST -> "Market Analyst";
            case STRATEGIST -> "Strategist";
        };
    }

    @Scheduled(fixedDelay = 300000)
    public void cleanupExpiredRooms() {
        long timeout = roomTimeoutMinutes > 0 ? roomTimeoutMinutes : 60;
        Instant cutoff = Instant.now().minus(timeout, ChronoUnit.MINUTES);
        List<TradingRoom> expired = new ArrayList<>();
        for (TradingRoom room : rooms.values()) {
            if (room.getLastActivity().isBefore(cutoff)) {
                expired.add(room);
            }
        }
        for (TradingRoom room : expired) {
            cleanupRoomMapping(room);
        }
        if (!expired.isEmpty()) {
            log.info("[CO-OP] {} expired room(s) cleaned up.", expired.size());
        }
    }

    // ==================== HELPERS ====================

    private BigDecimal computeDrawdown(BigDecimal initialCapital, List<ScenarioSessionDecision> decisions) {
        double initCap = initialCapital != null && initialCapital.compareTo(BigDecimal.ZERO) > 0
                ? initialCapital.doubleValue()
                : 10000.0;
        double running = initCap;
        double peak = initCap;
        double maxDd = 0.0;
        for (ScenarioSessionDecision d : decisions) {
            running += d.getResultPnl() != null ? d.getResultPnl().doubleValue() : 0.0;
            if (running > peak) peak = running;
            if (peak > 0.0) {
                double dd = ((peak - running) / peak) * 100.0;
                if (dd > maxDd) maxDd = dd;
            }
        }
        return BigDecimal.valueOf(maxDd).setScale(2, RoundingMode.HALF_UP);
    }

    private String generateRoomId() {
        return "ROOM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private String generateUniqueInviteCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                sb.append(chars.charAt(secureRandom.nextInt(chars.length())));
            }
            String code = sb.toString();
            if (!codeToRoom.containsKey(code)) {
                return code;
            }
        }
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }

    private String formatPseudo(User user) {
        if (user.getFirstName() != null && !user.getFirstName().isBlank()) {
            String last = (user.getLastName() != null && !user.getLastName().isBlank())
                    ? " " + user.getLastName().charAt(0) + "."
                    : "";
            return user.getFirstName().trim() + last;
        }
        return user.getEmail().split("@")[0];
    }

    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("<\\s*/?\\s*[a-zA-Z][^>]*>");
    private static final Pattern CONTROL_CHAR_PATTERN = Pattern.compile("[\\p{Cntrl}&&[^\n\r\t]]");

    private String sanitize(String input) {
        if (input == null) return "";
        String cleaned = CONTROL_CHAR_PATTERN.matcher(input).replaceAll("");
        cleaned = HTML_TAG_PATTERN.matcher(cleaned).replaceAll("");
        return cleaned.trim();
    }

    private void assertInProgress(TradingRoom room) {
        if (room.getStatus() != RoomStatus.IN_PROGRESS) {
            throw new BadRequestException("The mission is not in progress (status: " + room.getStatus() + ").");
        }
    }

    private String buildFreeCoachExplanation(
            PendingDecision pd,
            BigDecimal priceBefore,
            BigDecimal executedPrice,
            BigDecimal stepPnl,
            BigDecimal capitalAfter,
            String slOutcomeNote) {
        String capStr = capitalAfter.setScale(2, RoundingMode.HALF_UP).toPlainString();
        String pnlStr = (stepPnl.signum() >= 0 ? "+" : "") + stepPnl.setScale(2, RoundingMode.HALF_UP).toPlainString();
        if ("HOLD".equals(pd.getAction())) {
            return "Disciplined observation: €0 committed, capital preserved at €" + capStr + ".";
        }
        return String.format(Locale.US,
                "Strategy %s (%s%% committed%s) assessed on the market move (%s → %s): impact €%s (capital: €%s).%s",
                pd.getAction(),
                pd.getCapitalPercent(),
                pd.getRiskPercentOfCapital() != null ? ", SL risk " + pd.getRiskPercentOfCapital() + "%" : "",
                priceBefore,
                executedPrice,
                pnlStr,
                capStr,
                slOutcomeNote);
    }

    private WhatHappenedDto buildFreeWhatHappened(
            PendingDecision pd,
            BigDecimal stepPnl,
            boolean ruleMet,
            String ruleCode,
            BigDecimal priceBefore,
            BigDecimal executedPrice,
            String slOutcomeNote) {
        String pnlFormatted = (stepPnl.signum() >= 0 ? "+" : "") + stepPnl.setScale(2, RoundingMode.HALF_UP).toPlainString() + " €";
        String issue = ruleMet
                ? "Parameters in line with the risk rules (stop-loss and size under control)."
                : ("NO_STOP_LOSS".equals(ruleCode)
                        ? "No stop-loss set on a directional position."
                        : "Exposure or stop-loss risk above the recommended thresholds.");
        return WhatHappenedDto.builder()
                .decisionSummary(pd.getLabel())
                .effectSummary("Price " + priceBefore + " → " + executedPrice + " • Capital impact: " + pnlFormatted + "." + slOutcomeNote)
                .issueIdentified(issue)
                .whatToWatch("Batch 1 note: the result reflects the PriceEngine's single-step move; continuous multi-candle tracking comes in Batch 2.")
                .build();
    }

    private String buildBenevolentCoachExplanation(
            MarketScenarioCatalog.ChoiceDefinition chosen,
            BigDecimal stepPnl,
            BigDecimal capitalBefore,
            BigDecimal capitalAfter) {
        String pnlAbs = stepPnl.abs().setScale(2, RoundingMode.HALF_UP).toPlainString();
        String capAfterStr = capitalAfter.setScale(2, RoundingMode.HALF_UP).toPlainString();

        if (chosen.isRuleMet()) {
            if (chosen.getAction() == ChoiceAction.HOLD) {
                return "Good control from your team: you chose to observe without committing capital in an uncertain zone. Your capital remains preserved at €" + capAfterStr + ".";
            }
            return "Excellent coordination! Your team followed the risk plan (" + chosen.getCapitalPercent() + "% committed"
                    + (chosen.isStopLoss() ? " with a stop-loss" : "") + ") and generated a simulated result of +€" + pnlAbs + " (capital: €" + capAfterStr + ").";
        }

        if ("NO_STOP_LOSS".equals(chosen.getEvaluatedRule().name())) {
            return "Your team took a simulated loss of €" + pnlAbs + ". The position represented " + chosen.getCapitalPercent()
                    + "% of available capital and no stop-loss was set. Let's look together at how to better protect the next decision.";
        }
        if ("OVER_CONCENTRATION".equals(chosen.getEvaluatedRule().name())) {
            return "Your team took a simulated loss of €" + pnlAbs + " because the position size was too large ("
                    + chosen.getCapitalPercent() + "% of capital). Splitting your entries limits the impact of an adverse move.";
        }
        return "Your team recorded a simulated change of -€" + pnlAbs + " (capital: €" + capAfterStr
                + "). Let's review this step in the replay to understand what to watch before acting.";
    }

    private WhatHappenedDto buildWhatHappened(MarketScenarioCatalog.ChoiceDefinition chosen, BigDecimal stepPnl) {
        String decisionSummary = switch (chosen.getAction()) {
            case BUY_PERCENT -> "Simulated purchase of " + chosen.getCapitalPercent() + "% of capital" + (chosen.isStopLoss() ? " with a stop-loss." : " without a stop-loss.");
            case SHORT_PERCENT -> "Simulated short sale of " + chosen.getCapitalPercent() + "% of capital" + (chosen.isStopLoss() ? " with a stop-loss." : " without a stop-loss.");
            case SELL_ALL -> "Full close of the position to secure the portfolio.";
            case HOLD -> "Decision to wait and observe the market (0% committed).";
        };

        String pnlFormatted = (stepPnl.signum() >= 0 ? "+" : "") + stepPnl.setScale(2, RoundingMode.HALF_UP).toPlainString() + " €";
        String effectSummary = "Immediate impact on the team's capital: " + pnlFormatted + ".";

        String issueIdentified = chosen.isRuleMet()
                ? "No risk deviation detected: the decision respects the protection thresholds."
                : switch (chosen.getEvaluatedRule().name()) {
                    case "NO_STOP_LOSS" -> "No stop-loss: no loss limit was set in case of a reversal.";
                    case "OVER_CONCENTRATION" -> "Excessive exposure (" + chosen.getCapitalPercent() + "% of capital) on a single decision.";
                    default -> "Rushed entry or exit without a sufficient confirmation signal.";
                };

        String whatToWatch = chosen.isRuleMet()
                ? "Keep checking liquidity and the reward/risk ratio before every order."
                : "Check the position size (≤ 20%) and require a stop-loss before any Risk Manager approval.";

        return WhatHappenedDto.builder()
                .decisionSummary(decisionSummary)
                .effectSummary(effectSummary)
                .issueIdentified(issueIdentified)
                .whatToWatch(whatToWatch)
                .build();
    }

    private String resolveLearnedConcept(MarketScenarioCatalog.ChoiceDefinition chosen) {
        return switch (chosen.getEvaluatedRule().name()) {
            case "NO_STOP_LOSS" -> "Stop-Loss & Protection";
            case "OVER_CONCENTRATION" -> "Position Sizing";
            case "GOOD_PATIENCE" -> "Discipline & Patience";
            case "PANIC_SELL" -> "Emotional Control & Liquidity";
            default -> "Risk Management";
        };
    }

    private String resolveLearnedConceptDetail(MarketScenarioCatalog.ChoiceDefinition chosen) {
        return switch (chosen.getEvaluatedRule().name()) {
            case "NO_STOP_LOSS" -> "A stop-loss sets an automatic exit level so that a small mistake cannot turn into a major loss.";
            case "OVER_CONCENTRATION" -> "Limiting each position to 10-20% of capital stops a single adverse move from putting the team in danger.";
            case "GOOD_PATIENCE" -> "Waiting for a support to be confirmed or for the spread to settle is often the best decision on a trading floor.";
            case "PANIC_SELL" -> "Reacting in a panic during a volatility spike amplifies slippage and losses.";
            default -> "Consistency and sticking to the plan matter more than chasing a quick gain.";
        };
    }
}
