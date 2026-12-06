package tn.esprit.pi5eme.learning.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.catalog.ChallengeCatalog;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.catalog.XpCalculator;
import tn.esprit.pi5eme.learning.dto.response.ChallengeResponses.*;
import tn.esprit.pi5eme.learning.entity.ScenarioSession;
import tn.esprit.pi5eme.learning.entity.ScenarioSessionDecision;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;
import tn.esprit.pi5eme.learning.repository.ScenarioSessionRepository;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChallengeServiceImpl {

    private final ScenarioSessionRepository scenarioSessionRepository;
    private final AuthenticatedUserService authenticatedUserService;

    @org.springframework.beans.factory.annotation.Value("${app.learning.challenge.timezone:Europe/Paris}")
    private String timezoneId = "Europe/Paris";

    @org.springframework.beans.factory.annotation.Value("${app.learning.challenge.min-duration-seconds:30}")
    private int minDurationSeconds = 30;

    public java.time.ZoneId getChallengeZone() {
        try {
            return (timezoneId != null && !timezoneId.isBlank()) ? java.time.ZoneId.of(timezoneId) : ChallengeCatalog.IsoWeekPeriod.PARIS_ZONE;
        } catch (Exception e) {
            return ChallengeCatalog.IsoWeekPeriod.PARIS_ZONE;
        }
    }

    public LocalDateTime nowInZone() {
        return LocalDateTime.now(getChallengeZone());
    }

    @Transactional(readOnly = true)
    public List<ChallengeResponse> getAvailableChallenges() {
        return getAvailableChallenges(null, nowInZone());
    }

    @Transactional(readOnly = true)
    public List<ChallengeResponse> getAvailableChallenges(String periodKey, LocalDateTime referenceTime) {
        LocalDateTime now = referenceTime != null ? referenceTime : nowInZone();
        List<ScenarioSession> allCompleted = scenarioSessionRepository.findAllByStatusWithUser(ScenarioSessionStatus.COMPLETED);
        Long currentUserId = safeCurrentUserId();

        return ChallengeCatalog.getAll().stream()
                .filter(ChallengeCatalog.ChallengeDefinition::isActive)
                .map(def -> {
                    ChallengeCatalog.IsoWeekPeriod period = resolvePeriodForChallenge(def, periodKey, now);
                    List<RankedParticipant> ranked = rankSessionsForPeriod(allCompleted, def.getTargetScenarioCode(), period);
                    String scenarioTitle = MarketScenarioCatalog.findByCode(def.getTargetScenarioCode())
                            .map(MarketScenarioCatalog.ScenarioDefinition::getTitle)
                            .orElse(def.getTargetScenarioCode());
                    long secondsRemaining = computeSecondsRemaining(now, period.getPeriodEnd(), period.isPeriodEnded());

                    List<Top3Entry> top3 = ranked.stream()
                            .limit(3)
                            .map(r -> Top3Entry.builder()
                                    .rank(r.rank)
                                    .pseudo(r.pseudo)
                                    .score(r.session.getFinalScore())
                                    .build())
                            .toList();

                    Optional<RankedParticipant> myRankedOpt = currentUserId != null
                            ? ranked.stream().filter(r -> r.userId.equals(currentUserId)).findFirst()
                            : Optional.empty();

                    String monStatut = myRankedOpt.isPresent() ? "TERMINE" : "PAS_ENCORE_PARTICIPE";
                    BigDecimal monMeilleurScore = myRankedOpt.map(r -> r.session.getFinalScore()).orElse(null);
                    Integer monRang = myRankedOpt.map(r -> r.rank).orElse(null);
                    Integer monXpGagne = null;
                    if (myRankedOpt.isPresent()) {
                        int xp = XpCalculator.CHALLENGE_PARTICIPATION_XP;
                        if (period.isPeriodEnded()) {
                            xp += XpCalculator.computeChallengePodiumBonus(myRankedOpt.get().rank, true);
                        }
                        monXpGagne = xp;
                    }

                    RewardsSummary rewards = RewardsSummary.builder()
                            .participation(XpCalculator.CHALLENGE_PARTICIPATION_XP)
                            .rank1(def.getFirstPlaceBonusXp())
                            .rank2(def.getSecondPlaceBonusXp())
                            .rank3(def.getThirdPlaceBonusXp())
                            .build();

                    return ChallengeResponse.builder()
                            .code(def.getCode())
                            .title(def.getTitle())
                            .description(def.getDescription())
                            .category(def.getCategory())
                            .themeBadge(def.getThemeBadge())
                            .difficulty(def.getDifficulty())
                            .objectiveSummary(def.getObjectiveSummary())
                            .riskConstraintSummary(def.getRiskConstraintSummary())
                            .targetScore(def.getTargetScore())
                            .maxRiskAllowed(def.getMaxRiskAllowed())
                            .active(def.isActive())
                            .targetScenarioCode(def.getTargetScenarioCode())
                            .targetScenarioTitle(scenarioTitle)
                            .isoWeek(period.getPeriodKey())
                            .periodStart(period.getPeriodStart())
                            .periodEnd(period.getPeriodEnd())
                            .weekStart(period.getWeekStart())
                            .weekEnd(period.getWeekEnd())
                            .endsAt(period.getEndsAt())
                            .weekLabel(period.getWeekLabel())
                            .periodEnded(period.isPeriodEnded())
                            .secondsRemaining(secondsRemaining)
                            .participantsCount(ranked.size())
                            .nbParticipants(ranked.size())
                            .completionBonusXp(def.getCompletionBonusXp())
                            .firstPlaceBonusXp(def.getFirstPlaceBonusXp())
                            .secondPlaceBonusXp(def.getSecondPlaceBonusXp())
                            .thirdPlaceBonusXp(def.getThirdPlaceBonusXp())
                            .rewards(rewards)
                            .top3(top3)
                            .monStatut(monStatut)
                            .monMeilleurScore(monMeilleurScore)
                            .monRang(monRang)
                            .monXpGagne(monXpGagne)
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Page<ChallengeLeaderboardEntryResponse> getChallengeLeaderboard(String challengeCode, String periodKey, int page, int size) {
        return getChallengeLeaderboard(challengeCode, periodKey, page, size, LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public Page<ChallengeLeaderboardEntryResponse> getChallengeLeaderboard(
            String challengeCode,
            String periodKey,
            int page,
            int size,
            LocalDateTime referenceTime) {

        ChallengeCatalog.ChallengeDefinition def = ChallengeCatalog.findByCode(challengeCode)
                .orElseThrow(() -> new ResourceNotFoundException("Defi introuvable avec le code: " + challengeCode));

        LocalDateTime now = referenceTime != null ? referenceTime : LocalDateTime.now();
        ChallengeCatalog.IsoWeekPeriod period = resolvePeriodForChallenge(def, periodKey, now);

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);

        Long currentUserId = safeCurrentUserId();

        List<ScenarioSession> completedForScenario = scenarioSessionRepository
                .findByScenarioCodeAndStatusWithUser(def.getTargetScenarioCode(), ScenarioSessionStatus.COMPLETED);

        List<RankedParticipant> ranked = rankSessionsForPeriod(completedForScenario, def.getTargetScenarioCode(), period);
        Optional<MarketScenarioCatalog.ScenarioDefinition> scenDefOpt = MarketScenarioCatalog.findByCode(def.getTargetScenarioCode());

        List<ChallengeLeaderboardEntryResponse> allEntries = ranked.stream()
                .map(rp -> {
                    BigDecimal maxDd = BigDecimal.ZERO;
                    if (scenDefOpt.isPresent()) {
                        maxDd = ScenarioScoringEngine.compute(
                                scenDefOpt.get(),
                                rp.session.getDecisions() != null ? rp.session.getDecisions() : Collections.emptyList(),
                                rp.session.getInitialBalance(),
                                rp.session.getCurrentBalance()
                        ).getMaxDrawdownPercent();
                    }
                    return ChallengeLeaderboardEntryResponse.builder()
                            .rank(rp.rank)
                            .pseudo(rp.pseudo)
                            .bestScore(rp.session.getFinalScore())
                            .maxDrawdownPercent(maxDd)
                            .completedAt(effectiveTime(rp.session))
                            .isoWeek(period.getPeriodKey())
                            .podiumBonusXp(XpCalculator.getPotentialPodiumBonus(rp.rank))
                            .bonusAwarded(XpCalculator.computeChallengePodiumBonus(rp.rank, period.isPeriodEnded()) > 0)
                            .isCurrentUser(currentUserId != null && currentUserId.equals(rp.userId))
                            .build();
                })
                .collect(Collectors.toList());

        int start = Math.min(safePage * safeSize, allEntries.size());
        int end = Math.min(start + safeSize, allEntries.size());
        List<ChallengeLeaderboardEntryResponse> pageContent = allEntries.subList(start, end);

        return new PageImpl<>(pageContent, PageRequest.of(safePage, safeSize), allEntries.size());
    }

    @Transactional(readOnly = true)
    public List<UserChallengeStatusResponse> getMyChallenges() {
        return getMyChallenges(LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public List<UserChallengeStatusResponse> getMyChallenges(LocalDateTime referenceTime) {
        User currentUser = authenticatedUserService.getCurrentUser();
        LocalDateTime now = referenceTime != null ? referenceTime : LocalDateTime.now();

        List<ScenarioSession> allCompleted = scenarioSessionRepository.findAllByStatusWithUser(ScenarioSessionStatus.COMPLETED);

        return ChallengeCatalog.getAll().stream()
                .filter(ChallengeCatalog.ChallengeDefinition::isActive)
                .map(def -> {
                    ChallengeCatalog.IsoWeekPeriod currentPeriod = resolvePeriodForChallenge(def, null, now);
                    List<RankedParticipant> currentRanked = rankSessionsForPeriod(
                            allCompleted, def.getTargetScenarioCode(), currentPeriod);

                    Optional<RankedParticipant> myCurrentOpt = currentRanked.stream()
                            .filter(rp -> rp.userId.equals(currentUser.getId()))
                            .findFirst();

                    List<ScenarioSession> myScenarioSessions = allCompleted.stream()
                            .filter(s -> s.getUser() != null && currentUser.getId().equals(s.getUser().getId())
                                    && s.getScenarioCode() != null
                                    && s.getScenarioCode().equalsIgnoreCase(def.getTargetScenarioCode())
                                    && s.getFinalScore() != null)
                            .sorted(Comparator.comparing(this::effectiveTime, Comparator.nullsLast(Comparator.naturalOrder())))
                            .toList();

                    BigDecimal firstScore = myScenarioSessions.isEmpty() ? null : myScenarioSessions.get(0).getFinalScore();
                    BigDecimal bestAllTime = myScenarioSessions.stream()
                            .map(ScenarioSession::getFinalScore)
                            .max(BigDecimal::compareTo)
                            .orElse(null);
                    BigDecimal delta = (firstScore != null && bestAllTime != null)
                            ? bestAllTime.subtract(firstScore) : BigDecimal.ZERO;

                    PodiumHistory history = "WEEKLY".equalsIgnoreCase(def.getCategory())
                            ? computeUserPodiumHistoryForChallenge(currentUser.getId(), allCompleted, def.getTargetScenarioCode(), now)
                            : new PodiumHistory(0, Collections.emptyList());

                    return UserChallengeStatusResponse.builder()
                            .challengeCode(def.getCode())
                            .challengeTitle(def.getTitle())
                            .category(def.getCategory())
                            .difficulty(def.getDifficulty())
                            .targetScenarioCode(def.getTargetScenarioCode())
                            .isoWeek(currentPeriod.getPeriodKey())
                            .periodStart(currentPeriod.getPeriodStart())
                            .periodEnd(currentPeriod.getPeriodEnd())
                            .periodEnded(currentPeriod.isPeriodEnded())
                            .secondsRemaining(computeSecondsRemaining(now, currentPeriod.getPeriodEnd(), currentPeriod.isPeriodEnded()))
                            .participated(myCurrentOpt.isPresent())
                            .attemptsCount(myScenarioSessions.size())
                            .myBestScore(myCurrentOpt.map(rp -> rp.session.getFinalScore()).orElse(bestAllTime))
                            .myFirstScore(firstScore)
                            .improvementDelta(delta)
                            .myBestCompletedAt(myCurrentOpt.map(rp -> effectiveTime(rp.session)).orElse(null))
                            .myRank(myCurrentOpt.map(rp -> rp.rank).orElse(null))
                            .totalParticipants(currentRanked.size())
                            .projectedBonusXp(myCurrentOpt.map(rp -> XpCalculator.getPotentialPodiumBonus(rp.rank)).orElse(0))
                            .earnedBonusXp(history.totalEarnedXp)
                            .wonPeriods(history.wonPeriodKeys)
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public UserChallengeSummaryResponse getUserChallengeSummary() {
        User currentUser = authenticatedUserService.getCurrentUser();
        LocalDateTime now = LocalDateTime.now();
        List<ScenarioSession> allCompleted = scenarioSessionRepository.findAllByStatusWithUser(ScenarioSessionStatus.COMPLETED);
        return buildChallengeSummaryForUser(currentUser.getId(), allCompleted, now);
    }

    @Transactional(readOnly = true)
    public UserChallengeSummaryResponse buildChallengeSummaryForUser(Long userId, List<ScenarioSession> allCompleted, LocalDateTime now) {
        List<ScenarioSession> mySessions = allCompleted.stream()
                .filter(s -> s.getUser() != null && userId.equals(s.getUser().getId()) && s.getFinalScore() != null)
                .sorted(Comparator.comparing(this::effectiveTime, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        List<ScenarioSession> realPlayedSessions = mySessions.stream()
                .filter(s -> s.getDecisions() != null && !s.getDecisions().isEmpty())
                .toList();
        StreakStats streakStats = computeDailyStreaks(realPlayedSessions, now.toLocalDate());
        EngagementMetrics eng = computeEngagementMetrics(realPlayedSessions);
        int engagementXp = XpCalculator.computeChallengeEngagementBonusXp(
                eng.distinctCompletedScenarios,
                eng.distinctImprovedScenarios,
                eng.distinctLowRiskScenarios,
                streakStats.bestStreak
        );
        int podiumXp = computeWeeklyPodiumXp(userId, allCompleted, now);

        List<String> milestones = new ArrayList<>();
        if (eng.distinctCompletedScenarios >= 1) milestones.add("Premier defi releve (+20 XP)");
        if (eng.distinctImprovedScenarios >= 1) milestones.add("Progression de +10 pts sur un defi (+25 XP)");
        if (eng.distinctLowRiskScenarios >= 1) milestones.add("Bouclier du capital : drawdown <= 2% sans penalite (+25 XP)");
        if (streakStats.bestStreak >= 3) milestones.add("Serie de 3 jours actifs (+30 XP)");
        if (streakStats.bestStreak >= 7) milestones.add("Serie de 7 jours actifs (+75 XP)");
        if (podiumXp > 0) milestones.add("Podium hebdomadaire remporte (+" + podiumXp + " XP)");

        Map<String, ChallengeCatalog.ChallengeDefinition> byScenario = ChallengeCatalog.getAll().stream()
                .collect(Collectors.toMap(
                        c -> c.getTargetScenarioCode().toUpperCase(Locale.ROOT),
                        c -> c,
                        (first, second) -> "WEEKLY".equalsIgnoreCase(first.getCategory()) ? first : second
                ));

        List<ChallengeHistoryEntryResponse> recentHistory = mySessions.stream()
                .limit(15)
                .map(s -> {
                    MarketScenarioCatalog.ScenarioDefinition scen = MarketScenarioCatalog.findByCode(s.getScenarioCode()).orElse(null);
                    ScenarioScoringEngine.ScoringResult scoreRes = scen != null
                            ? ScenarioScoringEngine.compute(
                                    scen,
                                    s.getDecisions() != null ? s.getDecisions() : Collections.emptyList(),
                                    s.getInitialBalance(),
                                    s.getCurrentBalance())
                            : null;
                    ChallengeCatalog.ChallengeDefinition ch = s.getScenarioCode() != null
                            ? byScenario.get(s.getScenarioCode().toUpperCase(Locale.ROOT)) : null;

                    return ChallengeHistoryEntryResponse.builder()
                            .sessionId(s.getId())
                            .challengeCode(ch != null ? ch.getCode() : s.getScenarioCode())
                            .challengeTitle(ch != null ? ch.getTitle() : (scen != null ? scen.getTitle() : s.getScenarioCode()))
                            .category(ch != null ? ch.getCategory() : "SCENARIO")
                            .scenarioCode(s.getScenarioCode())
                            .finalScore(s.getFinalScore())
                            .disciplineScore(scoreRes != null ? scoreRes.getDisciplineScore() : BigDecimal.ZERO)
                            .riskManagementScore(scoreRes != null ? scoreRes.getRiskManagementScore() : BigDecimal.ZERO)
                            .pnlScore(scoreRes != null ? scoreRes.getPnlScore() : BigDecimal.ZERO)
                            .maxDrawdownPercent(scoreRes != null ? scoreRes.getMaxDrawdownPercent() : BigDecimal.ZERO)
                            .profitLoss(s.getProfitLoss())
                            .passed(s.getFinalScore().compareTo(ScenarioScoringEngine.PASSING_SCORE) >= 0)
                            .completedAt(effectiveTime(s))
                            .build();
                })
                .toList();

        return UserChallengeSummaryResponse.builder()
                .currentDailyStreak(streakStats.currentStreak)
                .bestDailyStreak(streakStats.bestStreak)
                .totalChallengesCompleted(mySessions.size())
                .distinctChallengesCompleted(eng.distinctCompletedScenarios)
                .totalEngagementBonusXp(engagementXp)
                .totalPodiumBonusXp(podiumXp)
                .unlockedMilestones(milestones)
                .recentHistory(recentHistory)
                .build();
    }

    @Transactional(readOnly = true)
    public ChallengeDuelComparisonResponse getChallengeDuelComparison(String challengeCode) {
        User currentUser = authenticatedUserService.getCurrentUser();
        ChallengeCatalog.ChallengeDefinition def = ChallengeCatalog.findByCode(challengeCode)
                .orElseThrow(() -> new ResourceNotFoundException("Defi introuvable: " + challengeCode));

        MarketScenarioCatalog.ScenarioDefinition scen = MarketScenarioCatalog.findByCode(def.getTargetScenarioCode())
                .orElseThrow(() -> new ResourceNotFoundException("Scenario introuvable: " + def.getTargetScenarioCode()));

        List<ScenarioSession> sessions = scenarioSessionRepository
                .findByScenarioCodeAndStatusWithUser(def.getTargetScenarioCode(), ScenarioSessionStatus.COMPLETED);

        ScenarioSession myBest = sessions.stream()
                .filter(s -> s.getUser() != null && currentUser.getId().equals(s.getUser().getId()) && s.getFinalScore() != null)
                .max(Comparator.comparing(ScenarioSession::getFinalScore))
                .orElse(null);

        ScenarioSession peerBest = sessions.stream()
                .filter(s -> s.getUser() != null && !currentUser.getId().equals(s.getUser().getId()) && s.getFinalScore() != null)
                .max(Comparator.comparing(ScenarioSession::getFinalScore))
                .orElse(null);

        ChallengeDuelComparisonResponse.DuelParticipantMetrics playerMetrics = myBest != null
                ? toDuelMetrics(ChallengeCatalog.formatPseudo(currentUser), true, myBest, scen)
                : null;

        ChallengeDuelComparisonResponse.DuelParticipantMetrics opponentMetrics = peerBest != null
                ? toDuelMetrics(ChallengeCatalog.formatPseudo(peerBest.getUser()), true, peerBest, scen)
                : ChallengeDuelComparisonResponse.DuelParticipantMetrics.builder()
                        .pseudo("Reference Academie (Cible)")
                        .realOpponent(false)
                        .finalScore(def.getTargetScore() != null ? def.getTargetScore() : ScenarioScoringEngine.PASSING_SCORE)
                        .disciplineScore(new BigDecimal("85.00"))
                        .riskManagementScore(new BigDecimal("82.00"))
                        .pnlScore(new BigDecimal("62.00"))
                        .maxDrawdownPercent(new BigDecimal("1.50"))
                        .profitLoss(BigDecimal.ZERO)
                        .build();

        String winner = "PENDING";
        String summary = "Terminez ce defi pour comparer votre discipline, risque et PnL en duel equitable.";
        if (playerMetrics != null) {
            int cmp = playerMetrics.getFinalScore().compareTo(opponentMetrics.getFinalScore());
            if (cmp > 0) {
                winner = "PLAYER";
                summary = "Victoire en duel ! Vous surpassez " + opponentMetrics.getPseudo()
                        + " (" + playerMetrics.getFinalScore() + " vs " + opponentMetrics.getFinalScore() + ").";
            } else if (cmp < 0) {
                winner = "OPPONENT";
                summary = opponentMetrics.getPseudo() + " conserve l'avantage ("
                        + opponentMetrics.getFinalScore() + " vs " + playerMetrics.getFinalScore()
                        + "). Ameliorez votre discipline ou reduisez votre drawdown pour reprendre la tete.";
            } else {
                winner = "DRAW";
                summary = "Egalite parfaite (" + playerMetrics.getFinalScore() + "/100).";
            }
        }

        return ChallengeDuelComparisonResponse.builder()
                .challengeCode(def.getCode())
                .challengeTitle(def.getTitle())
                .scenarioCode(def.getTargetScenarioCode())
                .userParticipated(playerMetrics != null)
                .player(playerMetrics)
                .opponent(opponentMetrics)
                .winner(winner)
                .summaryMessage(summary)
                .build();
    }

    @Transactional(readOnly = true)
    public ChallengeLeaderboardComparisonResponse compareWithLeader(String challengeCode, String periodKey) {
        User currentUser = authenticatedUserService.getCurrentUser();
        ChallengeCatalog.ChallengeDefinition def = ChallengeCatalog.findByCode(challengeCode)
                .orElseThrow(() -> new ResourceNotFoundException("Defi introuvable avec le code: " + challengeCode));

        LocalDateTime now = nowInZone();
        ChallengeCatalog.IsoWeekPeriod period = resolvePeriodForChallenge(def, periodKey, now);

        List<ScenarioSession> allCompleted = scenarioSessionRepository
                .findAllByStatusWithUser(ScenarioSessionStatus.COMPLETED);
        List<RankedParticipant> ranked = rankSessionsForPeriod(allCompleted, def.getTargetScenarioCode(), period);

        RankedParticipant leader = ranked.isEmpty() ? null : ranked.get(0);
        Optional<RankedParticipant> myRankedOpt = ranked.stream()
                .filter(rp -> rp.userId.equals(currentUser.getId()))
                .findFirst();

        MarketScenarioCatalog.ScenarioDefinition scenDef = MarketScenarioCatalog.findByCode(def.getTargetScenarioCode())
                .orElse(null);

        boolean userParticipated = myRankedOpt.isPresent();
        BigDecimal leaderScore = leader != null && leader.session.getFinalScore() != null ? leader.session.getFinalScore() : null;
        BigDecimal myScore = myRankedOpt.map(r -> r.session.getFinalScore()).orElse(null);
        String leaderPseudo = leader != null ? leader.pseudo : "Aucun participant";

        List<DecisionComparisonStep> comparisonSteps = new ArrayList<>();
        String summaryMessage;

        if (!userParticipated) {
            summaryMessage = "Vous n'avez pas encore terminé ce défi cette semaine. Participez pour comparer vos décisions avec le leader !";
        } else if (leader != null && leader.userId.equals(currentUser.getId())) {
            summaryMessage = "Félicitations ! Vous êtes actuellement le leader de ce défi (#1).";
            if (scenDef != null && myRankedOpt.get().session.getDecisions() != null) {
                for (ScenarioSessionDecision dec : myRankedOpt.get().session.getDecisions()) {
                    comparisonSteps.add(DecisionComparisonStep.builder()
                            .stepIndex(dec.getStepIndex())
                            .myChoice(dec.getChoiceId())
                            .leaderChoice(dec.getChoiceId())
                            .myRiskScore(dec.getRiskScoreAtDecision())
                            .leaderRiskScore(dec.getRiskScoreAtDecision())
                            .myPnl(dec.getResultPnl())
                            .leaderPnl(dec.getResultPnl())
                            .identical(true)
                            .educationalMessage("Décision de référence exécutée par vous-même.")
                            .build());
                }
            }
        } else if (leader != null) {
            summaryMessage = "Comparaison entre votre meilleure session (" + myScore + "/100) et le leader " + leaderPseudo + " (" + leaderScore + "/100).";
            Map<Integer, ScenarioSessionDecision> myDecMap = new HashMap<>();
            if (myRankedOpt.get().session.getDecisions() != null) {
                for (ScenarioSessionDecision d : myRankedOpt.get().session.getDecisions()) {
                    myDecMap.put(d.getStepIndex(), d);
                }
            }
            Map<Integer, ScenarioSessionDecision> leaderDecMap = new HashMap<>();
            if (leader.session.getDecisions() != null) {
                for (ScenarioSessionDecision d : leader.session.getDecisions()) {
                    leaderDecMap.put(d.getStepIndex(), d);
                }
            }

            int stepCount = scenDef != null && scenDef.getSteps() != null ? scenDef.getSteps().size() : Math.max(myDecMap.size(), leaderDecMap.size());
            for (int i = 1; i <= Math.max(stepCount, 1); i++) {
                ScenarioSessionDecision myDec = myDecMap.get(i);
                ScenarioSessionDecision lDec = leaderDecMap.get(i);
                boolean identical = myDec != null && lDec != null && Objects.equals(myDec.getChoiceId(), lDec.getChoiceId());
                String msg;
                if (identical) {
                    msg = "Accord parfait à l'étape " + i + " : vous avez sélectionné la même décision que le leader.";
                } else if (myDec != null && lDec != null) {
                    msg = "Divergence à l'étape " + i + " : votre choix (" + myDec.getChoiceId() + ") différait du leader (" + lDec.getChoiceId() + "). Le leader a privilégié une gestion de risque plus stricte.";
                } else {
                    msg = "Données partielles pour cette étape.";
                }

                comparisonSteps.add(DecisionComparisonStep.builder()
                        .stepIndex(i)
                        .myChoice(myDec != null ? myDec.getChoiceId() : "N/A")
                        .leaderChoice(lDec != null ? lDec.getChoiceId() : "N/A")
                        .myRiskScore(myDec != null ? myDec.getRiskScoreAtDecision() : null)
                        .leaderRiskScore(lDec != null ? lDec.getRiskScoreAtDecision() : null)
                        .myPnl(myDec != null ? myDec.getResultPnl() : null)
                        .leaderPnl(lDec != null ? lDec.getResultPnl() : null)
                        .identical(identical)
                        .educationalMessage(msg)
                        .build());
            }
        } else {
            summaryMessage = "Aucun leader enregistré pour cette période.";
        }

        return ChallengeLeaderboardComparisonResponse.builder()
                .challengeCode(def.getCode())
                .challengeTitle(def.getTitle())
                .scenarioCode(def.getTargetScenarioCode())
                .periodKey(period.getPeriodKey())
                .leaderPseudo(leaderPseudo)
                .leaderScore(leaderScore)
                .myScore(myScore)
                .userParticipated(userParticipated)
                .summaryMessage(summaryMessage)
                .steps(comparisonSteps)
                .build();
    }

    @Transactional(readOnly = true)
    public List<PastWeekPodiumResponse> getPastChallenges(String requestedWeek) {
        LocalDateTime now = nowInZone();
        List<ScenarioSession> allCompleted = scenarioSessionRepository
                .findAllByStatusWithUser(ScenarioSessionStatus.COMPLETED);

        Set<String> pastPeriodKeys = new TreeSet<>(Collections.reverseOrder());
        for (ScenarioSession s : allCompleted) {
            LocalDateTime ts = effectiveTime(s);
            if (ts != null) {
                ChallengeCatalog.IsoWeekPeriod p = ChallengeCatalog.IsoWeekPeriod.of(ts.toLocalDate(), now);
                if (p.isPeriodEnded()) {
                    pastPeriodKeys.add(p.getPeriodKey());
                }
            }
        }

        if (requestedWeek != null && !requestedWeek.isBlank()) {
            pastPeriodKeys.removeIf(k -> !k.equalsIgnoreCase(requestedWeek.trim()));
        }

        List<PastWeekPodiumResponse> result = new ArrayList<>();
        for (String periodKey : pastPeriodKeys) {
            ChallengeCatalog.IsoWeekPeriod period = ChallengeCatalog.IsoWeekPeriod.fromPeriodKey(periodKey, now);
            for (ChallengeCatalog.ChallengeDefinition def : ChallengeCatalog.getAll()) {
                if (!"WEEKLY".equalsIgnoreCase(def.getCategory())) {
                    continue;
                }
                List<RankedParticipant> ranked = rankSessionsForPeriod(allCompleted, def.getTargetScenarioCode(), period);
                if (ranked.isEmpty()) {
                    continue;
                }
                List<ChallengeLeaderboardEntryResponse> podium = ranked.stream()
                        .limit(3)
                        .map(rp -> ChallengeLeaderboardEntryResponse.builder()
                                .rank(rp.rank)
                                .pseudo(rp.pseudo)
                                .bestScore(rp.session.getFinalScore())
                                .maxDrawdownPercent(rp.session.getRiskScore())
                                .completedAt(effectiveTime(rp.session))
                                .isoWeek(period.getPeriodKey())
                                .podiumBonusXp(XpCalculator.computeChallengePodiumBonus(rp.rank, true))
                                .bonusAwarded(true)
                                .isCurrentUser(false)
                                .build())
                        .toList();

                result.add(PastWeekPodiumResponse.builder()
                        .periodKey(period.getPeriodKey())
                        .weekLabel(period.getWeekLabel())
                        .endsAt(period.getEndsAt())
                        .challengeCode(def.getCode())
                        .challengeTitle(def.getTitle())
                        .scenarioCode(def.getTargetScenarioCode())
                        .podium(podium)
                        .build());
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<UserChallengeHistoryResponse> getMyPastHistory() {
        User currentUser = authenticatedUserService.getCurrentUser();
        LocalDateTime now = nowInZone();
        List<ScenarioSession> allCompleted = scenarioSessionRepository
                .findAllByStatusWithUser(ScenarioSessionStatus.COMPLETED);

        Set<String> periodKeys = new TreeSet<>(Collections.reverseOrder());
        for (ScenarioSession s : allCompleted) {
            if (s.getUser() != null && currentUser.getId().equals(s.getUser().getId())) {
                LocalDateTime ts = effectiveTime(s);
                if (ts != null) {
                    ChallengeCatalog.IsoWeekPeriod p = ChallengeCatalog.IsoWeekPeriod.of(ts.toLocalDate(), now);
                    if (p.isPeriodEnded()) {
                        periodKeys.add(p.getPeriodKey());
                    }
                }
            }
        }

        List<UserChallengeHistoryResponse> history = new ArrayList<>();
        for (String periodKey : periodKeys) {
            ChallengeCatalog.IsoWeekPeriod period = ChallengeCatalog.IsoWeekPeriod.fromPeriodKey(periodKey, now);
            for (ChallengeCatalog.ChallengeDefinition def : ChallengeCatalog.getAll()) {
                List<RankedParticipant> ranked = rankSessionsForPeriod(allCompleted, def.getTargetScenarioCode(), period);
                Optional<RankedParticipant> myRank = ranked.stream()
                        .filter(r -> r.userId.equals(currentUser.getId()))
                        .findFirst();

                if (myRank.isPresent()) {
                    RankedParticipant rp = myRank.get();
                    int xp = XpCalculator.CHALLENGE_PARTICIPATION_XP + XpCalculator.computeChallengePodiumBonus(rp.rank, true);
                    boolean passed = rp.session.getFinalScore().compareTo(def.getTargetScore() != null ? def.getTargetScore() : ScenarioScoringEngine.PASSING_SCORE) >= 0;

                    history.add(UserChallengeHistoryResponse.builder()
                            .periodKey(period.getPeriodKey())
                            .weekLabel(period.getWeekLabel())
                            .challengeCode(def.getCode())
                            .challengeTitle(def.getTitle())
                            .category(def.getCategory())
                            .bestScore(rp.session.getFinalScore())
                            .rank(rp.rank)
                            .xpEarned(xp)
                            .completedAt(effectiveTime(rp.session))
                            .passedTarget(passed)
                            .build());
                }
            }
        }
        return history;
    }

    @Transactional(readOnly = true)
    public int computeTotalEarnedChallengeBonusXp(Long userId, LocalDateTime referenceTime) {
        LocalDateTime now = referenceTime != null ? referenceTime : LocalDateTime.now();
        List<ScenarioSession> allCompleted = scenarioSessionRepository.findAllByStatusWithUser(ScenarioSessionStatus.COMPLETED);
        return computeWeeklyPodiumXp(userId, allCompleted, now);
    }

    @Transactional(readOnly = true)
    public int computeChallengeEngagementBonusXp(Long userId, LocalDateTime referenceTime) {
        LocalDateTime now = referenceTime != null ? referenceTime : LocalDateTime.now();
        List<ScenarioSession> mySessions = scenarioSessionRepository.findByUserIdOrderByStartedAtDesc(userId).stream()
                .filter(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED
                        && s.getFinalScore() != null
                        && s.getDecisions() != null && !s.getDecisions().isEmpty())
                .toList();
        StreakStats streaks = computeDailyStreaks(mySessions, now.toLocalDate());
        EngagementMetrics eng = computeEngagementMetrics(mySessions);
        return XpCalculator.computeChallengeEngagementBonusXp(
                eng.distinctCompletedScenarios,
                eng.distinctImprovedScenarios,
                eng.distinctLowRiskScenarios,
                streaks.bestStreak
        );
    }

    private int computeWeeklyPodiumXp(Long userId, List<ScenarioSession> allCompleted, LocalDateTime now) {
        int totalBonus = 0;
        Set<String> rewardedScenarios = new HashSet<>();
        for (ChallengeCatalog.ChallengeDefinition def : ChallengeCatalog.getAll()) {
            if (!"WEEKLY".equalsIgnoreCase(def.getCategory())) {
                continue;
            }
            if (!rewardedScenarios.add(def.getTargetScenarioCode().toUpperCase(Locale.ROOT))) {
                continue;
            }
            PodiumHistory history = computeUserPodiumHistoryForChallenge(
                    userId, allCompleted, def.getTargetScenarioCode(), now);
            totalBonus += history.totalEarnedXp;
        }
        return totalBonus;
    }

    private ChallengeCatalog.IsoWeekPeriod resolvePeriodForChallenge(
            ChallengeCatalog.ChallengeDefinition def, String periodKey, LocalDateTime now) {
        if ("DAILY".equalsIgnoreCase(def.getCategory()) && (periodKey == null || periodKey.isBlank())) {
            LocalDate today = now.toLocalDate();
            LocalDateTime start = today.atStartOfDay();
            LocalDateTime end = today.atTime(LocalTime.of(23, 59, 59, 999_999_999));
            return ChallengeCatalog.IsoWeekPeriod.builder()
                    .isoYear(today.getYear())
                    .isoWeek(today.getDayOfYear())
                    .periodKey(today.toString())
                    .periodStart(start)
                    .periodEnd(end)
                    .periodEnded(false)
                    .build();
        }
        return (periodKey != null && !periodKey.isBlank())
                ? ChallengeCatalog.IsoWeekPeriod.fromPeriodKey(periodKey.trim(), now)
                : ChallengeCatalog.IsoWeekPeriod.current(now);
    }

    private long computeSecondsRemaining(LocalDateTime now, LocalDateTime end, boolean ended) {
        if (ended || now == null || end == null || now.isAfter(end)) {
            return 0L;
        }
        return Math.max(0L, Duration.between(now, end).getSeconds());
    }

    private Long safeCurrentUserId() {
        try {
            return authenticatedUserService.getCurrentUser().getId();
        } catch (Exception e) {
            return null;
        }
    }

    private ChallengeDuelComparisonResponse.DuelParticipantMetrics toDuelMetrics(
            String pseudo,
            boolean realOpponent,
            ScenarioSession session,
            MarketScenarioCatalog.ScenarioDefinition scen) {
        ScenarioScoringEngine.ScoringResult res = ScenarioScoringEngine.compute(
                scen,
                session.getDecisions() != null ? session.getDecisions() : Collections.emptyList(),
                session.getInitialBalance(),
                session.getCurrentBalance()
        );
        return ChallengeDuelComparisonResponse.DuelParticipantMetrics.builder()
                .pseudo(pseudo)
                .realOpponent(realOpponent)
                .finalScore(session.getFinalScore())
                .disciplineScore(res.getDisciplineScore())
                .riskManagementScore(res.getRiskManagementScore())
                .pnlScore(res.getPnlScore())
                .maxDrawdownPercent(res.getMaxDrawdownPercent())
                .profitLoss(session.getProfitLoss())
                .completedAt(effectiveTime(session))
                .build();
    }

    private StreakStats computeDailyStreaks(List<ScenarioSession> mySessions, LocalDate today) {
        TreeSet<LocalDate> activeDays = new TreeSet<>();
        for (ScenarioSession s : mySessions) {
            LocalDateTime ts = effectiveTime(s);
            if (ts != null) {
                activeDays.add(ts.toLocalDate());
            }
        }
        if (activeDays.isEmpty()) {
            return new StreakStats(0, 0);
        }
        int best = 0;
        int run = 0;
        LocalDate prev = null;
        for (LocalDate day : activeDays) {
            if (prev == null || prev.plusDays(1).equals(day)) {
                run++;
            } else {
                run = 1;
            }
            if (run > best) best = run;
            prev = day;
        }
        int current = 0;
        LocalDate cursor = activeDays.contains(today) ? today : (activeDays.contains(today.minusDays(1)) ? today.minusDays(1) : null);
        while (cursor != null && activeDays.contains(cursor)) {
            current++;
            cursor = cursor.minusDays(1);
        }
        return new StreakStats(current, best);
    }

    private EngagementMetrics computeEngagementMetrics(List<ScenarioSession> mySessions) {
        Map<String, List<ScenarioSession>> byScenario = new HashMap<>();
        for (ScenarioSession s : mySessions) {
            if (s.getScenarioCode() != null) {
                byScenario.computeIfAbsent(s.getScenarioCode().toUpperCase(Locale.ROOT), k -> new ArrayList<>()).add(s);
            }
        }
        int distinctCompleted = byScenario.size();
        int improvedCount = 0;
        int lowRiskCount = 0;

        for (Map.Entry<String, List<ScenarioSession>> entry : byScenario.entrySet()) {
            List<ScenarioSession> list = entry.getValue().stream()
                    .sorted(Comparator.comparing(this::effectiveTime, Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList();
            if (list.size() >= 2 && list.get(0).getFinalScore() != null) {
                BigDecimal first = list.get(0).getFinalScore();
                BigDecimal best = list.stream().map(ScenarioSession::getFinalScore).filter(Objects::nonNull).max(BigDecimal::compareTo).orElse(first);
                if (best.subtract(first).compareTo(new BigDecimal("10.00")) >= 0 && best.compareTo(ScenarioScoringEngine.PASSING_SCORE) >= 0) {
                    improvedCount++;
                }
            }
            Optional<MarketScenarioCatalog.ScenarioDefinition> defOpt = MarketScenarioCatalog.findByCode(entry.getKey());
            if (defOpt.isPresent()) {
                boolean hasLowRiskClean = list.stream().anyMatch(s -> {
                    ScenarioScoringEngine.ScoringResult res = ScenarioScoringEngine.compute(
                            defOpt.get(),
                            s.getDecisions() != null ? s.getDecisions() : Collections.emptyList(),
                            s.getInitialBalance(),
                            s.getCurrentBalance());
                    return res.isPassed()
                            && res.getMaxDrawdownPercent().compareTo(new BigDecimal("2.00")) <= 0
                            && (res.getPenaltiesApplied() == null || res.getPenaltiesApplied().isEmpty());
                });
                if (hasLowRiskClean) {
                    lowRiskCount++;
                }
            }
        }
        return new EngagementMetrics(distinctCompleted, improvedCount, lowRiskCount);
    }

    private record StreakStats(int currentStreak, int bestStreak) {}

    private record EngagementMetrics(int distinctCompletedScenarios, int distinctImprovedScenarios, int distinctLowRiskScenarios) {}

    private PodiumHistory computeUserPodiumHistoryForChallenge(
            Long userId,
            List<ScenarioSession> allCompleted,
            String targetScenarioCode,
            LocalDateTime now) {

        // Regrouper par cle de semaine ISO distincte toutes les sessions COMPLETED de ce scenario
        Set<String> distinctPeriodKeys = new TreeSet<>();
        for (ScenarioSession s : allCompleted) {
            if (s.getStatus() == ScenarioSessionStatus.COMPLETED
                    && s.getFinalScore() != null
                    && s.getScenarioCode() != null
                    && s.getScenarioCode().equalsIgnoreCase(targetScenarioCode)) {
                LocalDateTime ts = effectiveTime(s);
                if (ts != null) {
                    ChallengeCatalog.IsoWeekPeriod p = ChallengeCatalog.IsoWeekPeriod.of(ts.toLocalDate(), now);
                    if (p.isPeriodEnded()) {
                        distinctPeriodKeys.add(p.getPeriodKey());
                    }
                }
            }
        }

        int earnedXp = 0;
        List<String> wonPeriods = new ArrayList<>();

        for (String periodKey : distinctPeriodKeys) {
            ChallengeCatalog.IsoWeekPeriod endedPeriod = ChallengeCatalog.IsoWeekPeriod.fromPeriodKey(periodKey, now);
            if (!endedPeriod.isPeriodEnded()) {
                continue;
            }
            List<RankedParticipant> ranked = rankSessionsForPeriod(allCompleted, targetScenarioCode, endedPeriod);
            Optional<RankedParticipant> userRankOpt = ranked.stream()
                    .filter(rp -> rp.userId.equals(userId))
                    .findFirst();

            if (userRankOpt.isPresent()) {
                int bonus = XpCalculator.computeChallengePodiumBonus(userRankOpt.get().rank, true);
                if (bonus > 0) {
                    earnedXp += bonus;
                    wonPeriods.add(periodKey);
                }
            }
        }

        return new PodiumHistory(earnedXp, wonPeriods);
    }

    private List<RankedParticipant> rankSessionsForPeriod(
            List<ScenarioSession> sessions,
            String targetScenarioCode,
            ChallengeCatalog.IsoWeekPeriod period) {

        Comparator<ScenarioSession> sessionComparator = (a, b) -> {
            int scoreCmp = b.getFinalScore().compareTo(a.getFinalScore());
            if (scoreCmp != 0) {
                return scoreCmp;
            }
            BigDecimal riskA = a.getRiskScore() != null ? a.getRiskScore() : BigDecimal.ZERO;
            BigDecimal riskB = b.getRiskScore() != null ? b.getRiskScore() : BigDecimal.ZERO;
            int riskCmp = riskB.compareTo(riskA);
            if (riskCmp != 0) {
                return riskCmp;
            }
            LocalDateTime timeA = effectiveTime(a);
            LocalDateTime timeB = effectiveTime(b);
            if (timeA != null && timeB != null) {
                int timeCmp = timeA.compareTo(timeB);
                if (timeCmp != 0) {
                    return timeCmp;
                }
            }
            if (a.getId() != null && b.getId() != null) {
                return a.getId().compareTo(b.getId());
            }
            return 0;
        };

        // 1. Filtrer les sessions COMPLETED dans la periode ISO et regrouper par utilisateur
        Map<Long, List<ScenarioSession>> byUser = new LinkedHashMap<>();
        for (ScenarioSession s : sessions) {
            if (s.getStatus() == ScenarioSessionStatus.COMPLETED
                    && s.getFinalScore() != null
                    && s.getUser() != null
                    && s.getScenarioCode() != null
                    && s.getScenarioCode().equalsIgnoreCase(targetScenarioCode)) {

                // Anti-triche : exclure les sessions anormalement courtes (< minDurationSeconds, defaut 30s)
                LocalDateTime start = s.getStartedAt();
                LocalDateTime end = s.getCompletedAt();
                if (start != null && end != null && minDurationSeconds > 0) {
                    long duration = Math.abs(Duration.between(start, end).getSeconds());
                    if (duration < minDurationSeconds) {
                        continue;
                    }
                }

                LocalDateTime ts = effectiveTime(s);
                if (period.contains(ts)) {
                    byUser.computeIfAbsent(s.getUser().getId(), k -> new ArrayList<>()).add(s);
                }
            }
        }

        // 2. Retenir uniquement la meilleure session de chaque utilisateur (score max, puis date de fin la plus ancienne)
        List<ScenarioSession> bestPerUser = new ArrayList<>();
        for (List<ScenarioSession> userSessions : byUser.values()) {
            userSessions.sort(sessionComparator);
            bestPerUser.add(userSessions.get(0));
        }

        // 3. Trier l'ensemble des participants selon la meme regle (score decroissant, puis date de fin croissante)
        bestPerUser.sort(sessionComparator);

        List<RankedParticipant> result = new ArrayList<>(bestPerUser.size());
        for (int i = 0; i < bestPerUser.size(); i++) {
            ScenarioSession best = bestPerUser.get(i);
            result.add(new RankedParticipant(
                    i + 1,
                    best.getUser().getId(),
                    ChallengeCatalog.formatPseudo(best.getUser()),
                    best
            ));
        }
        return result;
    }

    private LocalDateTime effectiveTime(ScenarioSession s) {
        return s.getCompletedAt() != null ? s.getCompletedAt() : s.getStartedAt();
    }

    private record RankedParticipant(int rank, Long userId, String pseudo, ScenarioSession session) {}

    private record PodiumHistory(int totalEarnedXp, List<String> wonPeriodKeys) {}
}

