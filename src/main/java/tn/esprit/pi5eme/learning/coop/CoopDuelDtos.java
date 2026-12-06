package tn.esprit.pi5eme.learning.coop;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tn.esprit.pi5eme.learning.coop.CoopDtos.PlayerDto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class CoopDuelDtos {

    private CoopDuelDtos() {}

    public static final String EPHEMERAL_RANKING_NOTICE =
            "Classement Duel temporaire en mémoire — non persisté en base SQL.";

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateDuelRequest {
        private String scenarioCode;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JoinDuelRequest {
        @NotBlank(message = "Le code d'invitation du Duel est obligatoire.")
        private String inviteCode;
        private String preferredTeam; // "A" | "B" | "AUTO"
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OpenDuelSummaryDto {
        private String duelId;
        private String inviteCode;
        private String scenarioCode;
        private String missionName;
        private String asset;
        private String hostPseudo;
        private int teamACount;
        private int teamBCount;
        private int totalPlayers;
        private int maxPlayers;
        private String status;
        private Instant createdAt;
    }

    @Data
    @Builder
    public static class DuelFinalStepSummaryDto {
        private int stepIndex;
        private String action;
        private BigDecimal stepPnl;
        private boolean ruleMet;
        private String outcomeLabel;
    }

    /**
     * Vue publique compétitive d'une équipe dans le Duel.
     * STRICTEMENT CONFIDENTIEL : aucune donnée d'ordre en attente, de SL/TP, de justification ou de chat privé
     * n'est exposée pendant le match. Le détail des résultats n'est divulgué qu'une fois le duel COMPLETED.
     */
    @Data
    @Builder
    public static class DuelTeamPublicDto {
        private String teamCode; // "A" | "B"
        private String teamLabel; // "Équipe A" | "Équipe B"
        private List<PlayerDto> players;
        private int readyCount;
        private int maxPlayers;
        private String roomStatus;
        private int currentStep;
        private int totalSteps;
        private BigDecimal teamCapital;
        private BigDecimal currentDrawdownPercent;
        private boolean hasOpenPosition;
        private int completedDecisionsCount;

        // Renseignés uniquement lorsque le duel est COMPLETED
        private BigDecimal baseScore;
        private BigDecimal duelAdjustedScore;
        private BigDecimal passivityPenalty;
        private BigDecimal disciplineScore;
        private BigDecimal riskManagementScore;
        private BigDecimal pnlScore;
        private BigDecimal profitLoss;
        private List<DuelFinalStepSummaryDto> finalStepSummaries;
    }

    @Data
    @Builder
    public static class CoopDuelStateDto {
        private String eventType;
        private String duelId;
        private String inviteCode;
        private String status;
        private String scenarioCode;
        private String missionName;
        private String asset;
        private long sharedSeed;
        private BigDecimal initialCapital;
        private int duelTickIndex;
        private BigDecimal currentPrice;
        private List<BigDecimal> recentPrices;

        // Renseignés uniquement sur les réponses REST privées d'un participant (null sur broadcast /topic/duel)
        private String myTeam;
        private String myRoomId;

        private DuelTeamPublicDto teamA;
        private DuelTeamPublicDto teamB;

        private String winnerTeam; // TEAM_A | TEAM_B | DRAW | null
        private String finishReason;
        private String forfeitedByTeam;
        private String rankingSummary;
        private String ephemeralRankingNotice;
        private Instant startedAt;
        private Instant completedAt;
        private Instant timestamp;
    }
}
