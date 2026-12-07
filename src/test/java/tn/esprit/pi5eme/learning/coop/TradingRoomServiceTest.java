package tn.esprit.pi5eme.learning.coop;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ConflictException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.catalog.PriceEngine;
import tn.esprit.pi5eme.learning.coop.CoopDtos.ChatMessageDto;
import tn.esprit.pi5eme.learning.coop.CoopDtos.CoopRoomStateDto;
import tn.esprit.pi5eme.learning.coop.CoopDtos.OpenRoomSummaryDto;
import tn.esprit.pi5eme.learning.coop.CoopDtos.ProposeDecisionRequest;
import tn.esprit.pi5eme.learning.coop.TradingRoom.RoomStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TradingRoomServiceTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private TradingRoomService roomService;
    private User studentA;
    private User studentB;
    private User studentC;

    @BeforeEach
    void setUp() {
        roomService = new TradingRoomService(messagingTemplate);
        studentA = User.builder().id(101L).firstName("Sarah").lastName("Benali").email("sarah@esprit.tn").role(Role.ROLE_USER).build();
        studentB = User.builder().id(102L).firstName("Ahmed").lastName("Trabelsi").email("ahmed@esprit.tn").role(Role.ROLE_USER).build();
        studentC = User.builder().id(103L).firstName("Youssef").lastName("Gharbi").email("youssef@esprit.tn").role(Role.ROLE_USER).build();
    }

    @Test
    void fullCoopWorkflow_CreateJoinChatProposeRejectApproveComplete() {
        // 1. Étudiant A crée la salle
        TradingRoom room = roomService.createRoom(studentA, "COOP_FLASH_CRASH");
        assertNotNull(room.getRoomId());
        assertEquals(6, room.getInviteCode().length());
        assertEquals(RoomStatus.WAITING, room.getStatus());
        assertEquals(TradingRoom.PlayerRole.TRADER, room.getRoleOf(studentA.getId()));

        // 2. Étudiant A ne peut pas rejoindre sa propre salle comme joueur 2
        assertThrows(BadRequestException.class, () -> roomService.joinRoom(studentA, room.getInviteCode()));

        // 3. Étudiant B rejoint avec le code
        TradingRoom joined = roomService.joinRoom(studentB, room.getInviteCode());
        assertEquals(RoomStatus.READY, joined.getStatus());
        assertEquals(studentB.getId(), joined.getPlayer2Id());
        assertEquals(TradingRoom.PlayerRole.RISK_MANAGER, joined.getRoleOf(studentB.getId()));

        // 4. Un 3ème étudiant est refusé
        assertThrows(ConflictException.class, () -> roomService.joinRoom(studentC, room.getInviteCode()));

        // 5. Chat : suppression des balises HTML sans double échappement des symboles de trading
        ChatMessageDto chatMsg = roomService.sendChatMessage(studentA.getId(), "<b>On observe le carnet <= 20% ?</b>");
        assertFalse(chatMsg.getContent().contains("<b>"));
        assertFalse(chatMsg.getContent().contains("&lt;"));
        assertTrue(chatMsg.getContent().contains("On observe le carnet <= 20% ?"));

        // 6. Les deux joueurs se déclarent prêts -> démarrage automatique
        roomService.setReady(studentA.getId(), true);
        TradingRoom started = roomService.setReady(studentB.getId(), true);
        assertEquals(RoomStatus.IN_PROGRESS, started.getStatus());
        assertEquals(1, started.getCurrentStep());
        assertEquals(3, started.getTotalSteps());
        assertFalse(started.getAvailableChoices().isEmpty());

        // 7. Étape 1 : Risk Manager ne peut pas proposer (réservé au Trader)
        assertThrows(AccessDeniedException.class, () ->
                roomService.proposeDecision(studentB.getId(), new ProposeDecisionRequest("CFC_S1_C1", "test")));

        // 8. Trader propose un choix risqué, Risk Manager refuse
        roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest("CFC_S1_C2", "All-in rebond"));
        CoopRoomStateDto rejected = roomService.rejectDecision(studentB.getId(), "Trop risqué sans Stop-Loss !");
        assertEquals("DECISION_REJECTED", rejected.getEventType());
        assertEquals(1, rejected.getCurrentStep());

        // 9. Trader re-propose un choix discipliné, Risk Manager approuve -> passage à l'étape 2
        roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest("CFC_S1_C1", "On attend la stabilisation"));
        CoopRoomStateDto step2 = roomService.approveDecision(studentB.getId(), "Bien vu");
        assertEquals("DECISION_EXECUTED", step2.getEventType());
        assertEquals(2, step2.getCurrentStep());
        assertNotNull(step2.getLastDecisionFeedback());
        assertNotNull(step2.getLastDecisionFeedback().getDecisionId());
        assertNotNull(step2.getLastDecisionFeedback().getCoachExplanation());
        assertNotNull(step2.getLastDecisionFeedback().getWhatHappened());
        assertFalse(step2.getLastDecisionFeedback().getRecentPrices().isEmpty());
        assertEquals(1, step2.getDecisionHistory().size());
        assertNotNull(step2.getDecisionHistory().get(0).getReplaySnapshot());

        // Anti-double exécution : plus de proposition en attente
        assertThrows(BadRequestException.class, () -> roomService.approveDecision(studentB.getId(), "double"));

        // 10. Étape 2 et 3 -> fin de mission et scoring collectif via ScenarioScoringEngine
        roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest("CFC_S2_C1", "Entrée 15% + SL"));
        CoopRoomStateDto step3 = roomService.approveDecision(studentB.getId(), "OK");
        assertEquals(3, step3.getCurrentStep());

        roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest("CFC_S3_C1", "Prise de profit"));
        CoopRoomStateDto completed = roomService.approveDecision(studentB.getId(), "Clôture propre");
        assertEquals("GAME_COMPLETED", completed.getEventType());
        assertEquals("COMPLETED", completed.getStatus());
        assertNotNull(completed.getScoringSummary());
        assertTrue(completed.getScoringSummary().isPassed());
        assertTrue(completed.getScoringSummary().getFinalScore().doubleValue() >= 70.0);

        verify(messagingTemplate, atLeastOnce()).convertAndSend(anyString(), any(Object.class));
    }

    @Test
    void joinNonExistentRoom_ThrowsNotFound() {
        assertThrows(ResourceNotFoundException.class, () -> roomService.joinRoom(studentB, "NOPE99"));
    }

    @Test
    void losingDecisionWithoutStopLoss_ProducesBenevolentDebriefAndRemediationRule() {
        TradingRoom room = roomService.createRoom(studentA, "COOP_FLASH_CRASH");
        roomService.joinRoom(studentB, room.getInviteCode());
        roomService.setReady(studentA.getId(), true);
        roomService.setReady(studentB.getId(), true);

        // CFC_S1_C2 : 50% du capital sans Stop-Loss -> perte simulee de 8% de 5000 = -400.00 EUR
        roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest("CFC_S1_C2", "Achat rebond"));
        CoopRoomStateDto after = roomService.approveDecision(studentB.getId(), "Test sans SL");

        CoopDtos.DecisionFeedbackDto fb = after.getLastDecisionFeedback();
        assertNotNull(fb);
        assertFalse(fb.isRuleMet());
        assertEquals("NO_STOP_LOSS", fb.getEvaluatedRule());
        assertTrue(fb.getStepPnl().doubleValue() < 0);
        assertEquals(10000.0, fb.getCapitalBefore().doubleValue(), 0.01);
        assertEquals(9600.0, fb.getCurrentBalance().doubleValue(), 0.01);
        assertEquals(-400.0, fb.getStepPnl().doubleValue(), 0.01);
        assertTrue(fb.getCoachExplanation().contains("400.00"));
        assertEquals("Stop-Loss & Protection", fb.getLearnedConcept());
        assertNotNull(fb.getWhatHappened());
        assertTrue(fb.getWhatHappened().getIssueIdentified().toLowerCase().contains("stop-loss"));
    }

    @Test
    void squadFourPlayersWorkflow_RequiresAllFourReadyAndSupportsFloorRoles() {
        User studentD = User.builder().id(104L).firstName("Lina").lastName("Mansour").email("lina@esprit.tn").role(Role.ROLE_USER).build();

        // 1. Création en mode SQUAD (4 joueurs)
        TradingRoom squadRoom = roomService.createRoom(studentA, "COOP_FLASH_CRASH", "SQUAD");
        assertEquals(TradingRoom.RoomMode.SQUAD, squadRoom.getRoomMode());
        assertEquals(4, squadRoom.getMaxPlayers());
        assertEquals(RoomStatus.WAITING, squadRoom.getStatus());

        // Visible dans les salles ouvertes
        List<OpenRoomSummaryDto> openSquads = roomService.listOpenRooms(studentB.getId(), "SQUAD");
        assertTrue(openSquads.stream().anyMatch(r -> r.getRoomId().equals(squadRoom.getRoomId())));

        // 2. Joueur 2 (RISK_MANAGER) & Joueur 3 (ANALYST) rejoignent -> encore WAITING
        roomService.joinRoom(studentB, squadRoom.getInviteCode());
        TradingRoom after3 = roomService.joinRoom(studentC, squadRoom.getInviteCode());
        assertEquals(TradingRoom.PlayerRole.RISK_MANAGER, after3.getRoleOf(studentB.getId()));
        assertEquals(TradingRoom.PlayerRole.ANALYST, after3.getRoleOf(studentC.getId()));
        assertEquals(RoomStatus.WAITING, after3.getStatus());

        // 3. Impossible de démarrer manuellement avant le 4e joueur
        roomService.setReady(studentA.getId(), true);
        roomService.setReady(studentB.getId(), true);
        roomService.setReady(studentC.getId(), true);
        assertEquals(RoomStatus.WAITING, squadRoom.getStatus());
        assertThrows(BadRequestException.class, () -> roomService.startMissionManually(studentA.getId()));

        // 4. Joueur 4 (STRATEGIST) rejoint -> READY mais ne démarre qu'une fois les 4 prêts
        TradingRoom after4 = roomService.joinRoom(studentD, squadRoom.getInviteCode());
        assertEquals(TradingRoom.PlayerRole.STRATEGIST, after4.getRoleOf(studentD.getId()));
        assertEquals(RoomStatus.READY, after4.getStatus());

        TradingRoom started = roomService.setReady(studentD.getId(), true);
        assertEquals(RoomStatus.IN_PROGRESS, started.getStatus());

        // 5. Analyste publie une lecture marché & Stratège fixe le cadre stratégique
        CoopRoomStateDto withBrief = roomService.submitAnalystBrief(
                studentC.getId(),
                new CoopDtos.FloorBriefRequest("LIQUIDITY_DROP", "PROTECT", "Spread large sur le premier niveau bid."));
        assertNotNull(withBrief.getAnalystBrief());
        assertEquals("PROTECT", withBrief.getAnalystBrief().getRecommendedBias());

        CoopRoomStateDto withPlan = roomService.submitStrategistPlan(
                studentD.getId(),
                new CoopDtos.FloorPlanRequest(new java.math.BigDecimal("15"), true, "Attendre confirmation ou sizing <= 15% + SL."));
        assertNotNull(withPlan.getStrategistPlan());

        // 6. Trader propose -> Stratège valide l'alignement -> Risk Manager approuve
        roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest("CFC_S1_C1", "Observation prudente"));
        CoopRoomStateDto endorsed = roomService.endorseDecision(studentD.getId(), true, "Aligné avec le plan défensif");
        assertEquals("ENDORSED", endorsed.getPendingDecision().getStrategistStatus());

        CoopRoomStateDto step2 = roomService.approveDecision(studentB.getId(), "Validé par l'escouade");
        assertEquals(2, step2.getCurrentStep());
        assertNull(step2.getAnalystBrief());
        assertNull(step2.getStrategistPlan());
    }

    @Test
    void freeStrategyLot1_ComputesRiskMetricsDistinguishingExposedVsRiskedCapital() {
        // Cas 1 : EUR/USD (base EUR, cotation USD) -> 20% exposés (2000 EUR), SL à -1% -> ~0.20% risqué
        CoopRiskCalculator.RiskEvaluation eurUsdBuy = CoopRiskCalculator.validateAndCompute(
                "EUR/USD",
                new BigDecimal("10000.00"),
                new BigDecimal("1.1000"),
                tn.esprit.pi5eme.learning.enums.ChoiceAction.BUY_PERCENT,
                new BigDecimal("20"),
                new BigDecimal("1.0890"),
                new BigDecimal("1.1220"),
                null
        );
        assertEquals(new BigDecimal("2000.00"), eurUsdBuy.exposedCapitalEur());
        assertEquals(new BigDecimal("2000.00"), eurUsdBuy.positionUnits());
        assertEquals("EUR", eurUsdBuy.unitLabel());
        assertEquals(new BigDecimal("20.20"), eurUsdBuy.potentialLossEur());
        assertEquals(new BigDecimal("0.20"), eurUsdBuy.riskPercentOfCapital());
        assertEquals(new BigDecimal("1.94"), eurUsdBuy.riskRewardRatio());
        assertTrue(eurUsdBuy.riskViolations().isEmpty());

        // Cas 2 : SHORT_PERCENT sur EUR/USD -> relations inversées (SL > entrée, TP < entrée)
        CoopRiskCalculator.RiskEvaluation eurUsdShort = CoopRiskCalculator.validateAndCompute(
                "EUR/USD",
                new BigDecimal("10000.00"),
                new BigDecimal("1.1000"),
                tn.esprit.pi5eme.learning.enums.ChoiceAction.SHORT_PERCENT,
                new BigDecimal("20"),
                new BigDecimal("1.1110"),
                new BigDecimal("1.0780"),
                null
        );
        assertEquals(new BigDecimal("19.80"), eurUsdShort.potentialLossEur());
        assertEquals(new BigDecimal("0.20"), eurUsdShort.riskPercentOfCapital());
        assertEquals(new BigDecimal("2.06"), eurUsdShort.riskRewardRatio());

        // Cas 3 : SIM-BTCUSD (actif coté en USD, compte en EUR)
        CoopRiskCalculator.RiskEvaluation btcBuy = CoopRiskCalculator.validateAndCompute(
                "SIM-BTCUSD",
                new BigDecimal("10000.00"),
                new BigDecimal("60000.00"),
                tn.esprit.pi5eme.learning.enums.ChoiceAction.BUY_PERCENT,
                new BigDecimal("30"),
                new BigDecimal("54000.00"),
                new BigDecimal("72000.00"),
                null
        );
        assertEquals("BTC", btcBuy.unitLabel());
        assertEquals(new BigDecimal("3000.00"), btcBuy.exposedCapitalEur());
        assertEquals(new BigDecimal("300.00"), btcBuy.potentialLossEur());
        assertEquals(new BigDecimal("3.00"), btcBuy.riskPercentOfCapital());
        assertEquals(new BigDecimal("2.00"), btcBuy.riskRewardRatio());
        assertTrue(btcBuy.riskViolations().stream().anyMatch(v -> v.contains("High exposure")));
        assertTrue(btcBuy.riskViolations().stream().anyMatch(v -> v.contains("2% rule")));

        // Cas 4 : HOLD & SELL_ALL sans SL/TP requis
        CoopRiskCalculator.RiskEvaluation holdEval = CoopRiskCalculator.validateAndCompute(
                "EUR/USD",
                new BigDecimal("10000.00"),
                new BigDecimal("1.1000"),
                tn.esprit.pi5eme.learning.enums.ChoiceAction.HOLD,
                null, null, null, null
        );
        assertEquals(new BigDecimal("0.00"), holdEval.exposedCapitalEur());
        assertNull(holdEval.riskRewardRatio());
        assertTrue(holdEval.riskViolations().isEmpty());
    }

    @Test
    void freeStrategyLot1_RejectsInvalidParametersAndConcurrencyDoubleApprove() throws Exception {
        TradingRoom room = roomService.createRoom(studentA, "COOP_FLASH_CRASH", "DUO");
        roomService.joinRoom(studentB, room.getInviteCode());
        roomService.setReady(studentA.getId(), true);
        roomService.setReady(studentB.getId(), true);

        BigDecimal ref = room.getCurrentPrice();
        BigDecimal above = ref.add(new BigDecimal("0.0100"));
        BigDecimal below = ref.subtract(new BigDecimal("0.0100"));

        // Rejets validations directionnelles et bornes
        ProposeDecisionRequest badBuySl = new ProposeDecisionRequest(null, "BUY_PERCENT", new BigDecimal("10"), above, above, "SL inversé");
        assertThrows(BadRequestException.class, () -> roomService.proposeDecision(studentA.getId(), badBuySl));

        ProposeDecisionRequest badBuyTp = new ProposeDecisionRequest(null, "BUY_PERCENT", new BigDecimal("10"), below, below, "TP inversé");
        assertThrows(BadRequestException.class, () -> roomService.proposeDecision(studentA.getId(), badBuyTp));

        ProposeDecisionRequest badShortSl = new ProposeDecisionRequest(null, "SHORT_PERCENT", new BigDecimal("10"), below, below, "SL short inversé");
        assertThrows(BadRequestException.class, () -> roomService.proposeDecision(studentA.getId(), badShortSl));

        ProposeDecisionRequest badExposure = new ProposeDecisionRequest(null, "BUY_PERCENT", new BigDecimal("120"), below, above, "Expo > 100");
        assertThrows(BadRequestException.class, () -> roomService.proposeDecision(studentA.getId(), badExposure));

        // Proposition libre valide sans SL (signalée au Risk Manager) -> puis refusée (aucune exécution)
        ProposeDecisionRequest noSlProp = new ProposeDecisionRequest(null, "BUY_PERCENT", new BigDecimal("30"), null, above, "Entrée agressive");
        CoopRoomStateDto proposedNoSl = roomService.proposeDecision(studentA.getId(), noSlProp);
        assertTrue(proposedNoSl.getPendingDecision().isFreeStrategy());
        assertFalse(proposedNoSl.getPendingDecision().getRiskViolations().isEmpty());

        CoopRoomStateDto rejected = roomService.rejectDecision(studentB.getId(), "Stop-Loss requis et exposition <= 20%");
        assertEquals(1, rejected.getCurrentStep());
        assertEquals(10000.0, rejected.getTeamCapital().doubleValue(), 0.01);
        assertTrue(rejected.getDecisionHistory().isEmpty());

        // Proposition corrigée valide -> test concurrence sur approveDecision (1 seule exécution garantie)
        ProposeDecisionRequest validBuy = new ProposeDecisionRequest(null, "BUY_PERCENT", new BigDecimal("15"), below, above, "Plan corrigé avec SL/TP");
        CoopRoomStateDto proposedValid = roomService.proposeDecision(studentA.getId(), validBuy);
        assertEquals(new BigDecimal("1500.00"), proposedValid.getPendingDecision().getExposedCapitalEur());
        assertNotNull(proposedValid.getPendingDecision().getRiskPercentOfCapital());
        assertNotNull(proposedValid.getPendingDecision().getRiskRewardRatio());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        Callable<Boolean> approveTask = () -> {
            gate.await();
            try {
                roomService.approveDecision(studentB.getId(), "OK");
                return true;
            } catch (RuntimeException ex) {
                return false;
            }
        };
        Future<Boolean> f1 = pool.submit(approveTask);
        Future<Boolean> f2 = pool.submit(approveTask);
        gate.countDown();
        int successes = (f1.get() ? 1 : 0) + (f2.get() ? 1 : 0);
        pool.shutdown();

        assertEquals(1, successes, "Une seule exécution concurrente doit réussir");
        assertNotNull(room.getActivePosition(), "En Lot 2, l'approbation ouvre une position surveillée");
        assertEquals("OPEN", room.getActivePosition().getStatus());
        assertEquals(1, room.getCurrentStep());

        // Clôture au marché manuelle -> étape 2
        CoopRoomStateDto afterClose = roomService.closeActivePosition(studentA.getId());
        assertEquals(2, afterClose.getCurrentStep());
        assertNull(afterClose.getActivePosition());
        assertEquals(1, afterClose.getDecisionHistory().size());

        // HOLD libre sans SL/TP sur l'étape 2
        ProposeDecisionRequest holdProp = new ProposeDecisionRequest(null, "HOLD", null, null, null, "Pause tactique");
        CoopRoomStateDto holdProposed = roomService.proposeDecision(studentA.getId(), holdProp);
        assertEquals("HOLD", holdProposed.getPendingDecision().getAction());
        CoopRoomStateDto step3 = roomService.approveDecision(studentB.getId(), "Attente validée");
        assertEquals(3, step3.getCurrentStep());
    }

    @Test
    void lot2LiveMarket_DeterministicTrajectoryIdenticalAcrossPlayersAndReconnect() {
        TradingRoom room = roomService.createRoom(studentA, "COOP_FLASH_CRASH", "DUO");
        roomService.joinRoom(studentB, room.getInviteCode());
        roomService.setReady(studentA.getId(), true);
        roomService.setReady(studentB.getId(), true);

        BigDecimal p0 = room.getCurrentPrice();
        CoopRoomStateDto t1 = roomService.advanceRoomTick(room.getRoomId());
        CoopRoomStateDto t2 = roomService.advanceRoomTick(room.getRoomId());
        CoopRoomStateDto t3 = roomService.advanceRoomTick(room.getRoomId());

        assertEquals("MARKET_TICK", t3.getEventType());
        assertEquals(3, t3.getLiveTickIndex());
        assertEquals(3, t3.getStepTickCount());

        // Vérifier que les prix concordent à 100% avec PriceEngine.computeLiveStepPrice
        BigDecimal expected3 = PriceEngine.computeLiveStepPrice(
                room.getSeed(), room.getStepAnchorPrice(), room.getStepVolatility(), 1, 3);
        assertEquals(expected3, t3.getCurrentPrice());
        assertTrue(t3.getRecentPrices().contains(p0));
        assertEquals(expected3, t3.getRecentPrices().get(t3.getRecentPrices().size() - 1));

        // Déconnexion puis reconnexion d'un joueur : état exact préservé
        roomService.markConnected(studentB.getId(), false);
        CoopRoomStateDto reconnected = CoopRoomStateDto.from(
                roomService.findActiveRoomForUser(studentB.getId()).orElseThrow(), "PLAYER_CONNECTED");
        assertEquals(t3.getCurrentPrice(), reconnected.getCurrentPrice());
        assertEquals(3, reconnected.getLiveTickIndex());
        assertEquals(t3.getRecentPrices().size(), reconnected.getRecentPrices().size());
    }

    @Test
    void lot2BuyPosition_TriggersRealStopLossOnTrajectoryAndShortTriggersTakeProfit() {
        TradingRoom room = roomService.createRoom(studentA, "COOP_FLASH_CRASH", "DUO");
        roomService.joinRoom(studentB, room.getInviteCode());
        roomService.setReady(studentA.getId(), true);
        roomService.setReady(studentB.getId(), true);

        // Trouver de façon déterministe un tick qui descend sous l'entrée pour tester un Stop-Loss BUY réel
        BigDecimal entry = room.getCurrentPrice();
        int slTick = -1;
        BigDecimal minBelow = null;
        for (int t = 1; t <= 12; t++) {
            BigDecimal p = PriceEngine.computeLiveStepPrice(room.getSeed(), room.getStepAnchorPrice(), room.getStepVolatility(), 1, t);
            if (p.compareTo(entry) < 0) {
                slTick = t;
                minBelow = p;
                break;
            }
        }
        // Si ce seed particulier montait sur les 12 premiers ticks, forcer un seed déterministe descendant ou ajuster SL
        if (slTick < 0) {
            room.setSeed(123456L);
            entry = PriceEngine.computeTickPrice(123456L, new BigDecimal("1.0800"), new BigDecimal("0.0030"), 1);
            room.setStepAnchorPrice(entry);
            room.setCurrentPrice(entry);
            for (int t = 1; t <= 12; t++) {
                BigDecimal p = PriceEngine.computeLiveStepPrice(room.getSeed(), room.getStepAnchorPrice(), room.getStepVolatility(), 1, t);
                if (p.compareTo(entry) < 0) {
                    slTick = t;
                    minBelow = p;
                    break;
                }
            }
        }
        assertTrue(slTick >= 1 && minBelow != null);
        // Fixer SL juste au-dessus du cours atteint à slTick (tout en restant < entry)
        BigDecimal sl = minBelow.add(new BigDecimal("0.0001"));
        if (sl.compareTo(entry) >= 0) {
            sl = minBelow;
        }
        BigDecimal tp = entry.add(new BigDecimal("0.0500"));

        roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest(null, "BUY_PERCENT", new BigDecimal("20"), sl, tp, "Test déclenchement SL réel"));
        CoopRoomStateDto opened = roomService.approveDecision(studentB.getId(), "Ouverture BUY");
        assertEquals("POSITION_OPENED", opened.getEventType());
        assertEquals("OPEN", opened.getActivePosition().getStatus());

        CoopRoomStateDto last = opened;
        for (int i = 0; i < 15 && last.getCurrentStep() == 1; i++) {
            last = roomService.advanceRoomTick(room.getRoomId());
        }
        assertEquals("POSITION_CLOSED", last.getEventType());
        assertEquals(2, last.getCurrentStep());
        assertNull(last.getActivePosition());
        assertEquals(1, last.getDecisionHistory().size());
        assertTrue(last.getDecisionHistory().get(0).getRiskManagerDecision().startsWith("CLOSED_SL"));
        assertTrue(last.getDecisionHistory().get(0).getStepPnl().doubleValue() < 0);
        assertTrue(last.getTeamCapital().doubleValue() < 10000.0);
        // Aucun double-close possible après clôture
        assertThrows(BadRequestException.class, () -> roomService.closeActivePosition(studentA.getId()));

        // Étape 2 : tester SHORT_PERCENT déclenchant Take-Profit réel sur la trajectoire déterministe
        BigDecimal entry2 = last.getCurrentPrice();
        BigDecimal firstDown2 = null;
        for (int t = 1; t <= 14; t++) {
            BigDecimal p = PriceEngine.computeLiveStepPrice(room.getSeed(), room.getStepAnchorPrice(), room.getStepVolatility(), 2, t);
            if (p.compareTo(entry2) < 0) {
                firstDown2 = p;
                break;
            }
        }
        if (firstDown2 != null) {
            BigDecimal shortTp = firstDown2;
            BigDecimal shortSl = entry2.add(new BigDecimal("0.0500"));
            roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest(null, "SHORT_PERCENT", new BigDecimal("15"), shortSl, shortTp, "Test TP SHORT réel"));
            roomService.approveDecision(studentB.getId(), "Ouverture SHORT");
            CoopRoomStateDto step2Res = null;
            for (int i = 0; i < 15 && room.getCurrentStep() == 2; i++) {
                step2Res = roomService.advanceRoomTick(room.getRoomId());
            }
            assertNotNull(step2Res);
            assertEquals(3, step2Res.getCurrentStep());
            assertEquals(2, step2Res.getDecisionHistory().size());
            assertTrue(step2Res.getDecisionHistory().get(1).getRiskManagerDecision().startsWith("CLOSED_TP"));
            assertTrue(step2Res.getDecisionHistory().get(1).getStepPnl().doubleValue() > 0);
        }
    }

    @Test
    void lot2StaleProposalAndStepEndHorizon_ExpireOrCloseCleanlyWithoutBreakingScoring() {
        TradingRoom room = roomService.createRoom(studentA, "COOP_FLASH_CRASH", "DUO");
        roomService.joinRoom(studentB, room.getInviteCode());
        roomService.setReady(studentA.getId(), true);
        roomService.setReady(studentB.getId(), true);

        // 1. Tester obsolescence automatique d'une proposition dont le TP très serré est franchi par un tick
        BigDecimal entry1 = room.getCurrentPrice();
        BigDecimal nextTick1 = PriceEngine.computeLiveStepPrice(room.getSeed(), room.getStepAnchorPrice(), room.getStepVolatility(), 1, 1);
        if (nextTick1.compareTo(entry1) > 0) {
            roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest(null, "BUY_PERCENT", new BigDecimal("10"), entry1.subtract(new BigDecimal("0.0200")), nextTick1, "TP très serré"));
            CoopRoomStateDto expired = roomService.advanceRoomTick(room.getRoomId());
            assertEquals("PROPOSAL_EXPIRED", expired.getEventType());
            assertNull(room.getPendingDecision());
            assertThrows(BadRequestException.class, () -> roomService.approveDecision(studentB.getId(), "Trop tard"));
        }

        // 2. Tester qu'une phase d'analyse préalable (ex: 6 ticks) n'écourte pas la fenêtre de 15 ticks après ouverture
        for (int k = 0; k < 6; k++) {
            roomService.advanceRoomTick(room.getRoomId());
        }
        BigDecimal cur = room.getCurrentPrice();
        roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest(
                null, "BUY_PERCENT", new BigDecimal("10"), cur.subtract(new BigDecimal("0.2000")), cur.add(new BigDecimal("0.2000")), "Seuils larges"));
        roomService.approveDecision(studentB.getId(), "Valide");
        for (int i = 0; i < 14; i++) {
            CoopRoomStateDto mid = roomService.advanceRoomTick(room.getRoomId());
            assertEquals(1, mid.getCurrentStep(), "La position doit rester ouverte 14 ticks après ouverture");
            assertEquals(i + 1, mid.getStepTickCount());
        }
        CoopRoomStateDto horizonRes = roomService.advanceRoomTick(room.getRoomId());
        assertNotNull(horizonRes);
        assertEquals(2, horizonRes.getCurrentStep());
        assertTrue(horizonRes.getDecisionHistory().get(0).getRiskManagerDecision().startsWith("CLOSED_STEP_END"));

        // 3. Compléter les étapes 2 et 3 -> scoring 40/30/30 intact
        roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest(null, "HOLD", null, null, null, "Pause 2"));
        roomService.approveDecision(studentB.getId(), "OK 2");
        roomService.proposeDecision(studentA.getId(), new ProposeDecisionRequest(null, "HOLD", null, null, null, "Pause 3"));
        CoopRoomStateDto completed = roomService.approveDecision(studentB.getId(), "OK 3");
        assertEquals("GAME_COMPLETED", completed.getEventType());
        assertNotNull(completed.getScoringSummary());
        assertNotNull(completed.getScoringSummary().getFinalScore());
    }
}
