package tn.esprit.pi5eme.learning.coop;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Représentation en mémoire d'un Duel compétitif 2 contre 2 (Équipe A vs Équipe B).
 * Aucune entité JPA / table SQL : classement strictement éphémère en mémoire.
 */
@Getter
@Setter
public class CoopDuelMatch {

    public enum DuelStatus {
        WAITING_TEAMS,
        READY,
        IN_PROGRESS,
        COMPLETED,
        CANCELLED
    }

    private final String duelId;
    private final String inviteCode;
    private final String scenarioCode;
    private final String missionName;
    private final String asset;
    private final long sharedSeed;
    private final BigDecimal initialCapital;
    private final BigDecimal baseAnchorPrice;
    private final BigDecimal tickVolatility;

    private final String roomAId;
    private final String roomBId;
    private final Long hostUserId;
    private final String hostPseudo;

    private DuelStatus status = DuelStatus.WAITING_TEAMS;
    private int duelTickIndex = 0;
    private BigDecimal currentPrice;
    private List<BigDecimal> recentPrices = new ArrayList<>();

    private String winnerTeam; // TEAM_A | TEAM_B | DRAW
    private String finishReason;
    private String forfeitedByTeam; // "A" | "B" | null

    private BigDecimal teamADuelScore;
    private BigDecimal teamBDuelScore;
    private BigDecimal teamAPassivityPenalty = BigDecimal.ZERO;
    private BigDecimal teamBPassivityPenalty = BigDecimal.ZERO;
    private String rankingSummary;

    private final Instant createdAt = Instant.now();
    private Instant startedAt;
    private Instant completedAt;
    private Instant lastActivity = Instant.now();

    public CoopDuelMatch(
            String duelId,
            String inviteCode,
            String scenarioCode,
            String missionName,
            String asset,
            long sharedSeed,
            BigDecimal initialCapital,
            BigDecimal baseAnchorPrice,
            BigDecimal tickVolatility,
            String roomAId,
            String roomBId,
            Long hostUserId,
            String hostPseudo) {
        this.duelId = duelId;
        this.inviteCode = inviteCode;
        this.scenarioCode = scenarioCode;
        this.missionName = missionName;
        this.asset = asset;
        this.sharedSeed = sharedSeed;
        this.initialCapital = initialCapital;
        this.baseAnchorPrice = baseAnchorPrice;
        this.tickVolatility = tickVolatility;
        this.roomAId = roomAId;
        this.roomBId = roomBId;
        this.hostUserId = hostUserId;
        this.hostPseudo = hostPseudo;
        this.currentPrice = baseAnchorPrice;
    }

    public void touch() {
        this.lastActivity = Instant.now();
    }
}
