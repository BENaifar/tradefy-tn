package tn.esprit.pi5eme.learning.coop;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ConflictException;
import tn.esprit.pi5eme.learning.catalog.PriceEngine;
import tn.esprit.pi5eme.learning.coop.CoopDtos.CoopRoomStateDto;
import tn.esprit.pi5eme.learning.coop.CoopDtos.ProposeDecisionRequest;
import tn.esprit.pi5eme.learning.coop.CoopDuelDtos.CoopDuelStateDto;
import tn.esprit.pi5eme.learning.coop.CoopDuelDtos.OpenDuelSummaryDto;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class CoopDuelServiceTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private TradingRoomService roomService;
    private CoopDuelService duelService;

    private User aTrader;
    private User aRm;
    private User bTrader;
    private User bRm;

    @BeforeEach
    void setUp() {
        roomService = new TradingRoomService(messagingTemplate);
        duelService = new CoopDuelService(roomService, messagingTemplate);

        aTrader = User.builder().id(201L).firstName("Youssef").lastName("Kefi").email("a.trader@esprit.tn").role(Role.ROLE_USER).build();
        aRm = User.builder().id(202L).firstName("Nour").lastName("Ben Ali").email("a.rm@esprit.tn").role(Role.ROLE_USER).build();
        bTrader = User.builder().id(203L).firstName("Sami").lastName("Drissi").email("b.trader@esprit.tn").role(Role.ROLE_USER).build();
        bRm = User.builder().id(204L).firstName("Lina").lastName("Mansour").email("b.rm@esprit.tn").role(Role.ROLE_USER).build();
    }

    private CoopDuelStateDto createFullStartedDuel() {
        CoopDuelStateDto created = duelService.createDuel(aTrader, "COOP_FLASH_CRASH");
        String code = created.getInviteCode();

        // Visible dans les duels ouverts
        List<OpenDuelSummaryDto> open = duelService.listOpenDuels(bTrader.getId());
        assertTrue(open.stream().anyMatch(d -> d.getDuelId().equals(created.getDuelId())));

        // Équipe B rejoint et Équipe A complète
        duelService.joinDuel(bTrader, code, "B");
        duelService.joinDuel(aRm, code, "A");
        CoopDuelStateDto readyLobby = duelService.joinDuel(bRm, code, "B");
        assertEquals("READY", readyLobby.getStatus());

        // Impossible de démarrer avant que les 4 joueurs soient prêts
        duelService.setReady(aTrader.getId(), true);
        duelService.setReady(aRm.getId(), true);
        duelService.setReady(bTrader.getId(), true);
        assertThrows(BadRequestException.class, () -> duelService.startDuelManually(aTrader.getId()));

        // 4e joueur prêt -> démarrage simultané Équipe A et Équipe B
        CoopDuelStateDto started = duelService.setReady(bRm.getId(), true);
        assertEquals("IN_PROGRESS", started.getStatus());
        assertEquals("IN_PROGRESS", started.getTeamA().getRoomStatus());
        assertEquals("IN_PROGRESS", started.getTeamB().getRoomStatus());
        assertEquals(started.getCurrentPrice(), roomService.getActiveRoomOfUser(aTrader.getId()).getCurrentPrice());
        assertEquals(started.getCurrentPrice(), roomService.getActiveRoomOfUser(bTrader.getId()).getCurrentPrice());
        return started;
    }

    @Test
    void duel2v2FullMatch_SharedMarketConfidentialityIndependentPositionsAndWinnerRanking() throws Exception {
        CoopDuelStateDto started = createFullStartedDuel();
        String duelId = started.getDuelId();
        TradingRoom roomA = roomService.getActiveRoomOfUser(aTrader.getId());
        TradingRoom roomB = roomService.getActiveRoomOfUser(bTrader.getId());

        // 1. Isolation & Confidentialité stricte : aucune fuite inter-équipes ni Choix guidés
        assertTrue(duelService.isUserMemberOfDuel(aTrader.getId(), duelId));
        assertTrue(duelService.isUserMemberOfDuel(bRm.getId(), duelId));
        assertFalse(roomService.isUserMemberOfRoom(bTrader.getId(), roomA.getRoomId()));
        assertFalse(roomService.isUserMemberOfRoom(aTrader.getId(), roomB.getRoomId()));
        assertFalse(duelService.isUserMemberOfDuel(999L, duelId));

        assertThrows(BadRequestException.class, () ->
                roomService.proposeDecision(aTrader.getId(), new ProposeDecisionRequest("CFC_S1_C1", "Choix guidé interdit en duel")));
        assertThrows(AccessDeniedException.class, () ->
                roomService.proposeDecision(aRm.getId(), new ProposeDecisionRequest(null, "BUY_PERCENT", new BigDecimal("10"), null, null, "RM ne propose pas")));

        // Chat privé Équipe A diffusé uniquement sur /topic/room/{roomAId}/chat
        roomService.sendChatMessage(aTrader.getId(), "Stratégie secrète Équipe A : BUY 20%");
        verify(messagingTemplate, atLeastOnce()).convertAndSend(eq("/topic/room/" + roomA.getRoomId() + "/chat"), org.mockito.ArgumentMatchers.any(Object.class));

        // 2. Trajectoire partagée identique pour les deux équipes
        CoopDuelStateDto tick1 = duelService.advanceDuelTick(duelId);
        assertEquals("DUEL_TICK", tick1.getEventType());
        assertEquals(1, tick1.getDuelTickIndex());
        assertEquals(tick1.getCurrentPrice(), roomA.getCurrentPrice());
        assertEquals(tick1.getCurrentPrice(), roomB.getCurrentPrice());

        BigDecimal cur = tick1.getCurrentPrice();

        // 3. Équipe A : propose BUY 20% avec SL/TP réalistes, test double approbation bloquée + ouverture live
        BigDecimal slDown = null;
        BigDecimal tpUp = null;
        for (int t = 2; t <= 16; t++) {
            BigDecimal p = PriceEngine.computeLiveStepPrice(started.getSharedSeed(), cur, roomA.getStepVolatility(), 1, t);
            if (slDown == null && p.compareTo(cur) < 0) slDown = p;
            if (tpUp == null && p.compareTo(cur) > 0) tpUp = p;
        }
        // Fixer un TP serré si disponible, sinon SL/TP autour de cur
        BigDecimal slA = cur.subtract(new BigDecimal("0.0050"));
        BigDecimal tpA = tpUp != null ? tpUp : cur.add(new BigDecimal("0.0020"));

        roomService.proposeDecision(aTrader.getId(), new ProposeDecisionRequest(
                null, "BUY_PERCENT", new BigDecimal("20"), slA, tpA, "Achat encadré Équipe A"));

        // Vérifier que le DTO public du duel ne divulgue PAS les ordres ou SL/TP adverses pendant la partie
        CoopDuelStateDto publicWhilePlaying = duelService.getMyDuel(bTrader.getId()).orElseThrow();
        assertNull(publicWhilePlaying.getTeamA().getFinalStepSummaries());
        assertFalse(publicWhilePlaying.getTeamA().isHasOpenPosition());

        // Concurrence double approbation RM A -> 1 seule ouverture
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        Callable<Boolean> approveA = () -> {
            gate.await();
            try {
                roomService.approveDecision(aRm.getId(), "Validé A");
                return true;
            } catch (RuntimeException ex) {
                return false;
            }
        };
        Future<Boolean> fa1 = pool.submit(approveA);
        Future<Boolean> fa2 = pool.submit(approveA);
        gate.countDown();
        assertEquals(1, (fa1.get() ? 1 : 0) + (fa2.get() ? 1 : 0));
        pool.shutdown();
        assertEquals("OPEN", roomA.getActivePosition().getStatus());

        // Équipe B : reste en capital 100% libre pendant qu'Équipe A est en position, puis place un HOLD tactique étape 1
        assertNull(roomB.getActivePosition());
        roomService.proposeDecision(bTrader.getId(), new ProposeDecisionRequest(null, "HOLD", null, null, null, "Attente étape 1 B"));
        roomService.approveDecision(bRm.getId(), "OK HOLD 1");
        assertEquals(2, roomB.getCurrentStep());
        assertEquals(1, roomA.getCurrentStep());

        // Avancer les ticks : les deux salles gardent exactement le même prix courant
        for (int i = 0; i < 16 && roomA.getCurrentStep() == 1; i++) {
            CoopDuelStateDto dt = duelService.advanceDuelTick(duelId);
            assertEquals(dt.getCurrentPrice(), roomB.getCurrentPrice(), "L'avancement de B ou A ne doit jamais désynchroniser le marché");
        }
        if (roomA.getActivePosition() != null) {
            roomService.closeActivePosition(aTrader.getId());
        }
        assertEquals(2, roomA.getCurrentStep());

        // Déconnexion puis reconnexion de bRm : état préservé sans forfait
        roomService.markConnected(bRm.getId(), false);
        assertEquals("IN_PROGRESS", duelService.getMyDuel(bRm.getId()).orElseThrow().getStatus());
        roomService.markConnected(bRm.getId(), true);

        // Équipe A complète étapes 2 et 3 rapidement avant Équipe B
        roomService.proposeDecision(aTrader.getId(), new ProposeDecisionRequest(null, "HOLD", null, null, null, "Pause 2 A"));
        roomService.approveDecision(aRm.getId(), "OK 2 A");
        roomService.proposeDecision(aTrader.getId(), new ProposeDecisionRequest(null, "HOLD", null, null, null, "Pause 3 A"));
        roomService.approveDecision(aRm.getId(), "OK 3 A");
        assertEquals(TradingRoom.RoomStatus.COMPLETED, roomA.getStatus());

        // Le duel reste IN_PROGRESS tant que B n'a pas terminé, et le marché continue pour B sans modifier A
        CoopDuelStateDto midDuel = duelService.advanceDuelTick(duelId);
        assertEquals("IN_PROGRESS", midDuel.getStatus());
        assertEquals(midDuel.getCurrentPrice(), roomB.getCurrentPrice());

        // Équipe B fait 2 HOLD supplémentaires (100% HOLD sur 3 étapes -> pénalité d'inactivité Duel -15 pts !)
        roomService.proposeDecision(bTrader.getId(), new ProposeDecisionRequest(null, "HOLD", null, null, null, "HOLD 2 B"));
        roomService.approveDecision(bRm.getId(), "OK 2 B");
        roomService.proposeDecision(bTrader.getId(), new ProposeDecisionRequest(null, "HOLD", null, null, null, "HOLD 3 B"));
        roomService.approveDecision(bRm.getId(), "OK 3 B");

        CoopDuelStateDto finalState = duelService.getMyDuel(aTrader.getId()).orElseThrow();
        assertEquals("COMPLETED", finalState.getStatus());
        assertNotNull(finalState.getWinnerTeam());
        assertEquals(BigDecimal.ZERO.setScale(2), finalState.getTeamA().getPassivityPenalty());
        assertEquals(new BigDecimal("15.00"), finalState.getTeamB().getPassivityPenalty());
        assertTrue(finalState.getEphemeralRankingNotice().contains("en mémoire"));
        assertNotNull(finalState.getTeamA().getFinalStepSummaries());
    }

    @Test
    void duel2v2TieAndForfeit_HandlesExactDrawAndAbandonmentCleanly() {
        // 1. Cas d'égalité parfaite (même actions HOLD/mêmes résultats) -> DRAW
        CoopDuelStateDto duelDraw = createFullStartedDuel();
        for (int step = 1; step <= 3; step++) {
            roomService.proposeDecision(aTrader.getId(), new ProposeDecisionRequest(null, "HOLD", null, null, null, "HOLD " + step));
            roomService.approveDecision(aRm.getId(), "OK");
            roomService.proposeDecision(bTrader.getId(), new ProposeDecisionRequest(null, "HOLD", null, null, null, "HOLD " + step));
            roomService.approveDecision(bRm.getId(), "OK");
        }
        CoopDuelStateDto completedDraw = duelService.getMyDuel(aTrader.getId()).orElseThrow();
        assertEquals("COMPLETED", completedDraw.getStatus());
        assertEquals("DRAW", completedDraw.getWinnerTeam());
        assertTrue(completedDraw.getFinishReason().contains("Égalité parfaite"));

        // Nettoyer et tester forfait en cours de match
        duelService.leaveDuel(aTrader.getId());
        duelService.leaveDuel(aRm.getId());
        duelService.leaveDuel(bTrader.getId());
        duelService.leaveDuel(bRm.getId());

        CoopDuelStateDto duelForfeit = createFullStartedDuel();
        // bTrader abandonne pendant IN_PROGRESS -> Équipe A gagne par forfait
        duelService.leaveDuel(bTrader.getId());

        CoopDuelStateDto afterForfeit = duelService.getMyDuel(aTrader.getId()).orElseThrow();
        assertEquals("COMPLETED", afterForfeit.getStatus());
        assertEquals("TEAM_A", afterForfeit.getWinnerTeam());
        assertEquals("B", afterForfeit.getForfeitedByTeam());
        assertTrue(afterForfeit.getFinishReason().contains("forfait"));

        ArgumentCaptor<CoopDuelStateDto> captor = ArgumentCaptor.forClass(CoopDuelStateDto.class);
        verify(messagingTemplate, atLeastOnce()).convertAndSend(eq("/topic/duel/" + duelForfeit.getDuelId()), captor.capture());
        assertTrue(captor.getAllValues().stream().anyMatch(d -> "DUEL_COMPLETED".equals(d.getEventType())));
    }
}
