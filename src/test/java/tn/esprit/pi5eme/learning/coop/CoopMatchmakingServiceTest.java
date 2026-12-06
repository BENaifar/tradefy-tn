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
import tn.esprit.pi5eme.learning.coop.CoopDtos.CoopRoomStateDto;
import tn.esprit.pi5eme.learning.coop.CoopMatchmakingDtos.InvitationStatus;
import tn.esprit.pi5eme.learning.coop.CoopMatchmakingDtos.MatchmakingStateDto;
import tn.esprit.pi5eme.repository.UserRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CoopMatchmakingServiceTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;
    @Mock
    private UserRepository userRepository;

    private TradingRoomService roomService;
    private CoopMatchmakingService matchmakingService;
    private User studentA;
    private User studentB;
    private User studentC;

    @BeforeEach
    void setUp() {
        roomService = new TradingRoomService(messagingTemplate);
        matchmakingService = new CoopMatchmakingService(messagingTemplate, roomService, userRepository);
        studentA = User.builder().id(201L).firstName("Yasmine").lastName("T").email("yasmine@esprit.tn").role(Role.ROLE_USER).build();
        studentB = User.builder().id(202L).firstName("Alexandre").lastName("D").email("alexandre@esprit.tn").role(Role.ROLE_USER).build();
        studentC = User.builder().id(203L).firstName("Sami").lastName("K").email("sami@esprit.tn").role(Role.ROLE_USER).build();
    }

    @Test
    void invitationRequiresExplicitConsent_NoRoomUntilAccept_SecurityEnforced() {
        // 1. Aucun joueur disponible -> aucune invitation envoyée, aucune salle créée
        MatchmakingStateDto noMatch = matchmakingService.findPartnerAndInvite(studentA, "COOP_FLASH_CRASH");
        assertNull(noMatch.getOutgoingInvitation());
        assertTrue(roomService.findActiveRoomForUser(studentA.getId()).isEmpty());

        // 2. B se déclare volontairement disponible -> A cherche un partenaire -> invitation INVITED envoyée uniquement à B
        matchmakingService.setAvailability(studentA, false);
        matchmakingService.setAvailability(studentB, true);

        MatchmakingStateDto afterFind = matchmakingService.findPartnerAndInvite(studentA, "COOP_FLASH_CRASH");
        assertNotNull(afterFind.getOutgoingInvitation());
        assertEquals(InvitationStatus.INVITED, afterFind.getOutgoingInvitation().getStatus());
        String invId = afterFind.getOutgoingInvitation().getInvitationId();

        // Vérifier qu'AUCUNE salle n'est encore créée tant que B n'a pas accepté
        assertTrue(roomService.findActiveRoomForUser(studentA.getId()).isEmpty());
        assertTrue(roomService.findActiveRoomForUser(studentB.getId()).isEmpty());

        // Vérifier que seul B reçoit MATCH_INVITATION_RECEIVED sur sa file privée
        verify(messagingTemplate).convertAndSendToUser(
                eq("alexandre@esprit.tn"), eq("/queue/coop-matchmaking"), any(Object.class));

        // 3. Sécurité : ni A ni C ne peuvent accepter l'invitation destinée à B
        assertThrows(AccessDeniedException.class, () -> matchmakingService.acceptInvitation(studentA, invId));
        assertThrows(AccessDeniedException.class, () -> matchmakingService.acceptInvitation(studentC, invId));

        // 4. B accepte explicitement -> création unique de la salle (READY, 2/2, sans auto-démarrer)
        when(userRepository.findById(studentA.getId())).thenReturn(Optional.of(studentA));
        CoopRoomStateDto room = matchmakingService.acceptInvitation(studentB, invId);
        assertNotNull(room);
        assertEquals("READY", room.getStatus());
        assertEquals(studentA.getId(), room.getPlayer1().getUserId());
        assertEquals("TRADER", room.getPlayer1().getRole());
        assertEquals(studentB.getId(), room.getPlayer2().getUserId());
        assertEquals("RISK_MANAGER", room.getPlayer2().getRole());
        assertFalse(room.getPlayer1().isReady());
        assertFalse(room.getPlayer2().isReady());

        // Double acceptation impossible
        assertThrows(BadRequestException.class, () -> matchmakingService.acceptInvitation(studentB, invId));
    }

    @Test
    void declineInvitation_CreatesNoRoomAndLeavesBothFree() {
        matchmakingService.setAvailability(studentB, true);
        MatchmakingStateDto stateA = matchmakingService.findPartnerAndInvite(studentA, "COOP_FLASH_CRASH");
        String invId = stateA.getOutgoingInvitation().getInvitationId();

        MatchmakingStateDto afterDecline = matchmakingService.declineInvitation(studentB, invId);
        assertNull(afterDecline.getIncomingInvitation());
        assertTrue(roomService.findActiveRoomForUser(studentA.getId()).isEmpty());
        assertTrue(roomService.findActiveRoomForUser(studentB.getId()).isEmpty());
    }

    @Test
    void disconnectCancelsPendingInvitationAndClearsAvailability() {
        matchmakingService.setAvailability(studentB, true);
        MatchmakingStateDto stateA = matchmakingService.findPartnerAndInvite(studentA, "COOP_FLASH_CRASH");
        assertNotNull(stateA.getOutgoingInvitation());

        matchmakingService.handlePlayerDisconnect(studentB.getId());
        MatchmakingStateDto afterDisconnect = matchmakingService.getState(studentA.getId());
        assertNull(afterDisconnect.getOutgoingInvitation());
    }
}
