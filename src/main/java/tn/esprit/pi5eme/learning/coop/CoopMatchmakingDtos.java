package tn.esprit.pi5eme.learning.coop;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.learning.coop.CoopDtos.CoopRoomStateDto;

import java.time.Instant;

public final class CoopMatchmakingDtos {

    private CoopMatchmakingDtos() {}

    public enum InvitationStatus {
        INVITED,
        ACCEPTED,
        DECLINED,
        EXPIRED,
        CANCELLED
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AvailabilityRequest {
        private boolean available;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FindPartnerRequest {
        private String scenarioCode;
    }

    @Data
    @Builder
    public static class MatchInvitationDto {
        private String invitationId;
        private Long fromUserId;
        private String fromPseudo;
        private Long toUserId;
        private String toPseudo;
        private String scenarioCode;
        private String missionName;
        private InvitationStatus status;
        private Instant createdAt;
        private Instant expiresAt;
        private long remainingSeconds;
    }

    @Data
    @Builder
    public static class MatchmakingStateDto {
        private boolean available;
        private int availableCount;
        private MatchInvitationDto outgoingInvitation;
        private MatchInvitationDto incomingInvitation;
    }

    @Data
    @Builder
    public static class MatchmakingWsEventDto {
        private String eventType; // MATCH_INVITATION_RECEIVED, MATCH_INVITATION_SENT, MATCH_ACCEPTED, MATCH_DECLINED, MATCH_EXPIRED, MATCH_CANCELLED
        private String message;
        private MatchInvitationDto invitation;
        private CoopRoomStateDto roomState;
    }
}
