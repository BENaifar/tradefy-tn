package tn.esprit.pi5eme.learning.coop;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ConflictException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.coop.CoopDtos.CoopRoomStateDto;
import tn.esprit.pi5eme.learning.coop.CoopMatchmakingDtos.*;
import tn.esprit.pi5eme.repository.UserRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@RequiredArgsConstructor
@Slf4j
public class CoopMatchmakingService {

    private final SimpMessagingTemplate messagingTemplate;
    private final TradingRoomService tradingRoomService;
    private final UserRepository userRepository;

    private static final long INVITATION_TTL_SECONDS = 30;

    // userId -> AvailablePlayer (seulement les étudiants ayant volontairement activé "Disponible pour jouer")
    private final ConcurrentHashMap<Long, AvailablePlayer> availablePlayers = new ConcurrentHashMap<>();
    // invitationId -> MatchInvitation
    private final ConcurrentHashMap<String, MatchInvitation> invitations = new ConcurrentHashMap<>();
    // userId -> active invitationId (empêche les invitations multiples)
    private final ConcurrentHashMap<Long, String> userActiveInvitation = new ConcurrentHashMap<>();

    @Getter
    @Setter
    public static class AvailablePlayer {
        private final Long userId;
        private final String email;
        private final String pseudo;
        private final Instant availableSince;

        public AvailablePlayer(Long userId, String email, String pseudo) {
            this.userId = userId;
            this.email = email;
            this.pseudo = pseudo;
            this.availableSince = Instant.now();
        }
    }

    @Getter
    @Setter
    public static class MatchInvitation {
        private final String invitationId;
        private final Long fromUserId;
        private final String fromEmail;
        private final String fromPseudo;
        private final Long toUserId;
        private final String toEmail;
        private final String toPseudo;
        private final String scenarioCode;
        private final String missionName;
        private final Instant createdAt;
        private final Instant expiresAt;
        private InvitationStatus status = InvitationStatus.INVITED;
        private final AtomicBoolean resolved = new AtomicBoolean(false);

        public MatchInvitation(
                String invitationId,
                Long fromUserId, String fromEmail, String fromPseudo,
                Long toUserId, String toEmail, String toPseudo,
                String scenarioCode, String missionName,
                Instant expiresAt) {
            this.invitationId = invitationId;
            this.fromUserId = fromUserId;
            this.fromEmail = fromEmail;
            this.fromPseudo = fromPseudo;
            this.toUserId = toUserId;
            this.toEmail = toEmail;
            this.toPseudo = toPseudo;
            this.scenarioCode = scenarioCode;
            this.missionName = missionName;
            this.createdAt = Instant.now();
            this.expiresAt = expiresAt;
        }
    }

    // ==================== DISPONIBILITÉ VOLONTAIRE ====================

    public MatchmakingStateDto setAvailability(User user, boolean available) {
        if (available) {
            if (tradingRoomService.findActiveRoomForUser(user.getId()).isPresent()) {
                throw new ConflictException("You are already in an active CO-OP room.");
            }
            availablePlayers.put(user.getId(), new AvailablePlayer(user.getId(), user.getEmail(), formatPseudo(user)));
            log.info("[CO-OP MATCH] userId={} is now available to play", user.getId());
        } else {
            availablePlayers.remove(user.getId());
            log.info("[CO-OP MATCH] userId={} is no longer available", user.getId());
        }
        return getState(user.getId());
    }

    // ==================== RECHERCHE & INVITATION ====================

    public MatchmakingStateDto findPartnerAndInvite(User requester, String scenarioCode) {
        if (tradingRoomService.findActiveRoomForUser(requester.getId()).isPresent()) {
            throw new ConflictException("You are already in an active CO-OP room.");
        }

        String existingInvId = userActiveInvitation.get(requester.getId());
        if (existingInvId != null) {
            MatchInvitation existing = invitations.get(existingInvId);
            if (existing != null && existing.getStatus() == InvitationStatus.INVITED && Instant.now().isBefore(existing.getExpiresAt())) {
                throw new ConflictException("An invitation is already pending. Wait or cancel it first.");
            }
            userActiveInvitation.remove(requester.getId());
        }

        String resolvedCode = (scenarioCode == null || scenarioCode.isBlank()) ? "COOP_FLASH_CRASH" : scenarioCode.trim();
        MarketScenarioCatalog.ScenarioDefinition scenarioDef = MarketScenarioCatalog.findByCode(resolvedCode)
                .orElseThrow(() -> new ResourceNotFoundException("Scenario not found: " + resolvedCode));

        // Rechercher un partenaire volontairement disponible (B != A, pas en salle, pas déjà invité)
        AvailablePlayer candidate = null;
        for (AvailablePlayer p : availablePlayers.values()) {
            if (p.getUserId().equals(requester.getId())) continue;
            if (tradingRoomService.findActiveRoomForUser(p.getUserId()).isPresent()) continue;
            String pInvId = userActiveInvitation.get(p.getUserId());
            if (pInvId != null) {
                MatchInvitation pInv = invitations.get(pInvId);
                if (pInv != null && pInv.getStatus() == InvitationStatus.INVITED && Instant.now().isBefore(pInv.getExpiresAt())) {
                    continue;
                }
            }
            candidate = p;
            break;
        }

        if (candidate == null) {
            // Aucun partenaire disponible pour l'instant : le demandeur devient automatiquement disponible
            availablePlayers.put(requester.getId(), new AvailablePlayer(requester.getId(), requester.getEmail(), formatPseudo(requester)));
            return getState(requester.getId());
        }

        String invId = "INV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Instant expiresAt = Instant.now().plusSeconds(INVITATION_TTL_SECONDS);

        MatchInvitation inv = new MatchInvitation(
                invId,
                requester.getId(), requester.getEmail(), formatPseudo(requester),
                candidate.getUserId(), candidate.getEmail(), candidate.getPseudo(),
                scenarioDef.getCode(), scenarioDef.getTitle(),
                expiresAt
        );

        invitations.put(invId, inv);
        userActiveInvitation.put(requester.getId(), invId);
        userActiveInvitation.put(candidate.getUserId(), invId);

        MatchInvitationDto dto = toDto(inv);

        // Notification privée sécurisée uniquement vers B (destinataire) et confirmation d'envoi vers A
        sendPrivateEvent(candidate.getEmail(), MatchmakingWsEventDto.builder()
                .eventType("MATCH_INVITATION_RECEIVED")
                .message(inv.getFromPseudo() + " invites you to play CO-OP: " + inv.getMissionName())
                .invitation(dto)
                .build());

        sendPrivateEvent(requester.getEmail(), MatchmakingWsEventDto.builder()
                .eventType("MATCH_INVITATION_SENT")
                .message("Invitation sent to " + candidate.getPseudo() + ". Waiting for them to accept...")
                .invitation(dto)
                .build());

        log.info("[CO-OP MATCH] Invitation {} sent from userId={} to userId={}", invId, requester.getId(), candidate.getUserId());
        return getState(requester.getId());
    }

    // ==================== ACCEPTATION EXPLICITE PAR B ====================

    public CoopRoomStateDto acceptInvitation(User recipient, String invitationId) {
        MatchInvitation inv = invitations.get(invitationId);
        if (inv == null) {
            throw new ResourceNotFoundException("Invitation not found or expired.");
        }

        // Vérification stricte côté serveur : seul le destinataire réel B peut accepter
        if (!inv.getToUserId().equals(recipient.getId())) {
            throw new AccessDeniedException("You are not the recipient of this invitation.");
        }

        synchronized (inv) {
            if (inv.getStatus() != InvitationStatus.INVITED) {
                throw new BadRequestException("This invitation is no longer pending (status: " + inv.getStatus() + ").");
            }
            if (Instant.now().isAfter(inv.getExpiresAt())) {
                expireInvitationInternal(inv);
                throw new BadRequestException("This invitation has expired.");
            }
            if (!inv.getResolved().compareAndSet(false, true)) {
                throw new ConflictException("This invitation has already been handled.");
            }

            User userA = userRepository.findById(inv.getFromUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("Partner not found."));

            inv.setStatus(InvitationStatus.ACCEPTED);
            availablePlayers.remove(inv.getFromUserId());
            availablePlayers.remove(inv.getToUserId());
            userActiveInvitation.remove(inv.getFromUserId(), inv.getInvitationId());
            userActiveInvitation.remove(inv.getToUserId(), inv.getInvitationId());

            // Création unique de la salle CO-OP avec les 2 joueurs (statut READY, en attente de "Je suis prêt")
            TradingRoom room = tradingRoomService.createMatchedRoom(userA, recipient, inv.getScenarioCode());
            CoopRoomStateDto roomDto = CoopRoomStateDto.from(room, "PLAYER_JOINED");
            MatchInvitationDto invDto = toDto(inv);

            sendPrivateEvent(inv.getFromEmail(), MatchmakingWsEventDto.builder()
                    .eventType("MATCH_ACCEPTED")
                    .message(inv.getToPseudo() + " accepted your invitation! Entering the room...")
                    .invitation(invDto)
                    .roomState(roomDto)
                    .build());

            sendPrivateEvent(inv.getToEmail(), MatchmakingWsEventDto.builder()
                    .eventType("MATCH_ACCEPTED")
                    .message("Invitation accepted! You are joining the room as Risk Manager.")
                    .invitation(invDto)
                    .roomState(roomDto)
                    .build());

            log.info("[CO-OP MATCH] Invitation {} ACCEPTED by userId={} -> room {}", invitationId, recipient.getId(), room.getRoomId());
            return roomDto;
        }
    }

    // ==================== REFUS EXPLICITE PAR B ====================

    public MatchmakingStateDto declineInvitation(User recipient, String invitationId) {
        MatchInvitation inv = invitations.get(invitationId);
        if (inv == null) {
            throw new ResourceNotFoundException("Invitation not found.");
        }
        if (!inv.getToUserId().equals(recipient.getId())) {
            throw new AccessDeniedException("You are not the recipient of this invitation.");
        }

        synchronized (inv) {
            if (inv.getStatus() != InvitationStatus.INVITED) {
                return getState(recipient.getId());
            }
            if (!inv.getResolved().compareAndSet(false, true)) {
                return getState(recipient.getId());
            }

            inv.setStatus(InvitationStatus.DECLINED);
            userActiveInvitation.remove(inv.getFromUserId(), inv.getInvitationId());
            userActiveInvitation.remove(inv.getToUserId(), inv.getInvitationId());

            MatchInvitationDto invDto = toDto(inv);
            sendPrivateEvent(inv.getFromEmail(), MatchmakingWsEventDto.builder()
                    .eventType("MATCH_DECLINED")
                    .message(inv.getToPseudo() + " declined the invitation. You can look for another partner.")
                    .invitation(invDto)
                    .build());

            sendPrivateEvent(inv.getToEmail(), MatchmakingWsEventDto.builder()
                    .eventType("MATCH_DECLINED")
                    .message("Invitation declined.")
                    .invitation(invDto)
                    .build());

            log.info("[CO-OP MATCH] Invitation {} DECLINED by userId={}", invitationId, recipient.getId());
            return getState(recipient.getId());
        }
    }

    // ==================== ANNULATION PAR A ====================

    public MatchmakingStateDto cancelInvitation(User requester, String invitationId) {
        MatchInvitation inv = invitations.get(invitationId);
        if (inv == null) {
            return getState(requester.getId());
        }
        if (!inv.getFromUserId().equals(requester.getId())) {
            throw new AccessDeniedException("Only the sender can cancel this invitation.");
        }

        synchronized (inv) {
            if (inv.getStatus() != InvitationStatus.INVITED) {
                return getState(requester.getId());
            }
            if (!inv.getResolved().compareAndSet(false, true)) {
                return getState(requester.getId());
            }

            inv.setStatus(InvitationStatus.CANCELLED);
            userActiveInvitation.remove(inv.getFromUserId(), inv.getInvitationId());
            userActiveInvitation.remove(inv.getToUserId(), inv.getInvitationId());

            MatchInvitationDto invDto = toDto(inv);
            sendPrivateEvent(inv.getToEmail(), MatchmakingWsEventDto.builder()
                    .eventType("MATCH_CANCELLED")
                    .message(inv.getFromPseudo() + " cancelled the invitation.")
                    .invitation(invDto)
                    .build());

            sendPrivateEvent(inv.getFromEmail(), MatchmakingWsEventDto.builder()
                    .eventType("MATCH_CANCELLED")
                    .message("Invitation cancelled.")
                    .invitation(invDto)
                    .build());

            log.info("[CO-OP MATCH] Invitation {} CANCELLED by userId={}", invitationId, requester.getId());
            return getState(requester.getId());
        }
    }

    // ==================== ÉTAT & DÉCONNEXIONS & EXPIRATION ====================

    public MatchmakingStateDto getState(Long userId) {
        boolean isAvail = availablePlayers.containsKey(userId);
        MatchInvitationDto outgoing = null;
        MatchInvitationDto incoming = null;

        String invId = userActiveInvitation.get(userId);
        if (invId != null) {
            MatchInvitation inv = invitations.get(invId);
            if (inv != null && inv.getStatus() == InvitationStatus.INVITED) {
                if (Instant.now().isAfter(inv.getExpiresAt())) {
                    expireInvitationInternal(inv);
                } else if (inv.getFromUserId().equals(userId)) {
                    outgoing = toDto(inv);
                } else if (inv.getToUserId().equals(userId)) {
                    incoming = toDto(inv);
                }
            }
        }

        return MatchmakingStateDto.builder()
                .available(isAvail)
                .availableCount(availablePlayers.size())
                .outgoingInvitation(outgoing)
                .incomingInvitation(incoming)
                .build();
    }

    public void handlePlayerDisconnect(Long userId) {
        if (userId == null) return;
        availablePlayers.remove(userId);
        String invId = userActiveInvitation.get(userId);
        if (invId != null) {
            MatchInvitation inv = invitations.get(invId);
            if (inv != null && inv.getStatus() == InvitationStatus.INVITED) {
                synchronized (inv) {
                    if (inv.getStatus() == InvitationStatus.INVITED && inv.getResolved().compareAndSet(false, true)) {
                        inv.setStatus(InvitationStatus.CANCELLED);
                        userActiveInvitation.remove(inv.getFromUserId(), inv.getInvitationId());
                        userActiveInvitation.remove(inv.getToUserId(), inv.getInvitationId());
                        String otherEmail = inv.getFromUserId().equals(userId) ? inv.getToEmail() : inv.getFromEmail();
                        sendPrivateEvent(otherEmail, MatchmakingWsEventDto.builder()
                                .eventType("MATCH_CANCELLED")
                                .message("The other student disconnected. The invitation has been cancelled.")
                                .invitation(toDto(inv))
                                .build());
                    }
                }
            }
        }
    }

    @Scheduled(fixedDelay = 2000)
    public void expirePendingInvitations() {
        Instant now = Instant.now();
        for (MatchInvitation inv : invitations.values()) {
            if (inv.getStatus() == InvitationStatus.INVITED && now.isAfter(inv.getExpiresAt())) {
                expireInvitationInternal(inv);
            }
        }
    }

    private void expireInvitationInternal(MatchInvitation inv) {
        synchronized (inv) {
            if (inv.getStatus() != InvitationStatus.INVITED || !inv.getResolved().compareAndSet(false, true)) {
                return;
            }
            inv.setStatus(InvitationStatus.EXPIRED);
            userActiveInvitation.remove(inv.getFromUserId(), inv.getInvitationId());
            userActiveInvitation.remove(inv.getToUserId(), inv.getInvitationId());

            MatchInvitationDto dto = toDto(inv);
            sendPrivateEvent(inv.getFromEmail(), MatchmakingWsEventDto.builder()
                    .eventType("MATCH_EXPIRED")
                    .message("The invitation sent to " + inv.getToPseudo() + " expired without a reply.")
                    .invitation(dto)
                    .build());

            sendPrivateEvent(inv.getToEmail(), MatchmakingWsEventDto.builder()
                    .eventType("MATCH_EXPIRED")
                    .message("The invitation from " + inv.getFromPseudo() + " has expired.")
                    .invitation(dto)
                    .build());

            log.info("[CO-OP MATCH] Invitation {} EXPIRED", inv.getInvitationId());
        }
    }

    private void sendPrivateEvent(String userEmail, MatchmakingWsEventDto payload) {
        if (userEmail == null || userEmail.isBlank()) return;
        messagingTemplate.convertAndSendToUser(userEmail, "/queue/coop-matchmaking", payload);
    }

    private MatchInvitationDto toDto(MatchInvitation inv) {
        long rem = Math.max(0, Duration.between(Instant.now(), inv.getExpiresAt()).getSeconds());
        return MatchInvitationDto.builder()
                .invitationId(inv.getInvitationId())
                .fromUserId(inv.getFromUserId())
                .fromPseudo(inv.getFromPseudo())
                .toUserId(inv.getToUserId())
                .toPseudo(inv.getToPseudo())
                .scenarioCode(inv.getScenarioCode())
                .missionName(inv.getMissionName())
                .status(inv.getStatus())
                .createdAt(inv.getCreatedAt())
                .expiresAt(inv.getExpiresAt())
                .remainingSeconds(rem)
                .build();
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
}
