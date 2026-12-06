package tn.esprit.pi5eme.learning.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ConflictException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.PriceEngine;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.catalog.XpCalculator;
import tn.esprit.pi5eme.learning.dto.request.ScenarioDecisionRequest;
import tn.esprit.pi5eme.learning.dto.request.StartScenarioRequest;
import tn.esprit.pi5eme.learning.dto.response.ScenarioResponses.*;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.entity.ScenarioSession;
import tn.esprit.pi5eme.learning.entity.ScenarioSessionDecision;
import tn.esprit.pi5eme.learning.enums.ChoiceAction;
import tn.esprit.pi5eme.learning.enums.ScenarioSessionStatus;
import tn.esprit.pi5eme.learning.enums.ScenarioType;
import tn.esprit.pi5eme.learning.repository.ScenarioSessionRepository;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;
import tn.esprit.pi5eme.learning.security.CourseAccessPolicy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class MarketSimulationServiceImpl {

    private final ScenarioSessionRepository scenarioSessionRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final CourseAccessPolicy courseAccessPolicy;

    @Transactional(readOnly = true)
    public List<ScenarioDefinitionResponse> getAvailableScenarios(ScenarioType typeFilter) {
        User currentUser = authenticatedUserService.getCurrentUser();
        List<ScenarioSession> userSessions = scenarioSessionRepository.findByUserIdOrderByStartedAtDesc(currentUser.getId());

        return MarketScenarioCatalog.getAll().stream()
                .filter(s -> typeFilter == null || s.getType() == typeFilter)
                .map(def -> mapCatalogToResponse(def, userSessions, currentUser.getId()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ScenarioDefinitionResponse getScenarioByCode(String code) {
        User currentUser = authenticatedUserService.getCurrentUser();
        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Scenario introuvable avec le code: " + code));

        List<ScenarioSession> userSessions = scenarioSessionRepository.findByUserIdAndScenarioCode(currentUser.getId(), def.getCode());
        return mapCatalogToResponse(def, userSessions, currentUser.getId());
    }

    @Transactional
    public ScenarioSessionResponse startExerciseSession(String idOrCode) {
        if (idOrCode == null || idOrCode.isBlank()) {
            throw new BadRequestException("Identifiant ou code d'exercice manquant.");
        }
        String trimmed = idOrCode.trim();
        Optional<MarketScenarioCatalog.ScenarioDefinition> defOpt = MarketScenarioCatalog.findByCode(trimmed);

        if (defOpt.isEmpty() && trimmed.matches("^\\d+$")) {
            int num = Integer.parseInt(trimmed);
            List<MarketScenarioCatalog.ScenarioDefinition> exercises = MarketScenarioCatalog.getAll().stream()
                    .filter(s -> s.getType() == ScenarioType.EXERCISE)
                    .toList();
            defOpt = exercises.stream()
                    .filter(s -> s.getCoursePosition() == num)
                    .findFirst();
            if (defOpt.isEmpty() && num >= 1 && num <= exercises.size()) {
                defOpt = Optional.of(exercises.get(num - 1));
            }
        }

        MarketScenarioCatalog.ScenarioDefinition def = defOpt
                .orElseThrow(() -> new ResourceNotFoundException("Exercice introuvable avec l'identifiant ou code: " + idOrCode));

        if (def.getType() != ScenarioType.EXERCISE) {
            throw new BadRequestException("Le scenario '" + def.getCode() + "' n'est pas de type EXERCISE.");
        }

        return startScenarioSession(new StartScenarioRequest(def.getCode()));
    }

    @Transactional
    public ScenarioSessionResponse startScenarioSession(StartScenarioRequest request) {
        User currentUser = authenticatedUserService.getCurrentUser();
        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(request.getScenarioCode())
                .orElseThrow(() -> new ResourceNotFoundException("Scenario introuvable: " + request.getScenarioCode()));

        // Verification du verrouillage du cours associe via CourseAccessPolicy unique
        courseAccessPolicy.assertCanAccessScenario(currentUser.getId(), def);

        // Verification d'unicite d'une session ACTIVE pour cet utilisateur et ce scenario
        Optional<ScenarioSession> activeOpt = scenarioSessionRepository
                .findFirstByUserIdAndScenarioCodeAndStatus(currentUser.getId(), def.getCode(), ScenarioSessionStatus.IN_PROGRESS);
        if (activeOpt.isPresent()) {
            throw new ConflictException("Une session est deja active (ID #" + activeOpt.get().getId() + ") pour ce scenario. Terminez-la avant d'en demarrer une nouvelle.");
        }

        long seed = System.currentTimeMillis() + new Random().nextLong(500000);
        ScenarioSession session = ScenarioSession.builder()
                .user(currentUser)
                .scenarioCode(def.getCode())
                .seed(seed)
                .currentStep(1)
                .initialBalance(def.getInitialCapital())
                .currentBalance(def.getInitialCapital())
                .finalBalance(def.getInitialCapital())
                .status(ScenarioSessionStatus.IN_PROGRESS)
                .startedAt(LocalDateTime.now())
                .profitLoss(BigDecimal.ZERO)
                .riskScore(BigDecimal.ZERO)
                .finalScore(BigDecimal.ZERO)
                .feedback("Session demarree. En attente de vos choix pedagogiques.")
                .decisions(new ArrayList<>())
                .build();

        ScenarioSession saved = scenarioSessionRepository.save(session);
        log.info("Session de scenario pedagogique #{} creee pour userId={} (scenario {})",
                saved.getId(), currentUser.getId(), def.getTitle());

        return mapSessionToResponse(saved, def, currentUser.getId());
    }

    @Transactional(readOnly = true)
    public ScenarioStepResponse getCurrentStep(Long sessionId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        ScenarioSession session = scenarioSessionRepository.findByIdAndUserId(sessionId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Session introuvable: " + sessionId));

        if (session.getStatus() != ScenarioSessionStatus.IN_PROGRESS) {
            throw new BadRequestException("Cette session n'est plus en cours (statut: " + session.getStatus() + ").");
        }

        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(session.getScenarioCode())
                .orElseThrow(() -> new ResourceNotFoundException("Scenario introuvable: " + session.getScenarioCode()));

        int currentStep = session.getCurrentStep();
        if (currentStep > def.getSteps().size()) {
            throw new BadRequestException("Toutes les etapes de cet exercice ont ete franchies. Veuillez finaliser la session via POST /finish.");
        }

        MarketScenarioCatalog.StepDefinition step = def.getSteps().stream()
                .filter(s -> s.getIndex() == currentStep)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Etape " + currentStep + " introuvable pour ce scenario"));

        BigDecimal currentPrice = PriceEngine.computeTickPrice(session.getSeed(), def.getBasePrice(), def.getTickVolatility(), currentStep);
        List<BigDecimal> recentPrices = PriceEngine.generateRecentTicks(session.getSeed(), def.getBasePrice(), def.getTickVolatility(), currentStep, 5);

        List<ScenarioStepResponse.ChoicePlayResponse> choices = step.getChoices().stream()
                .map(c -> ScenarioStepResponse.ChoicePlayResponse.builder()
                        .choiceId(c.getId())
                        .label(c.getLabel())
                        .action(c.getAction())
                        .capitalPercent(c.getCapitalPercent())
                        .stopLoss(c.isStopLoss())
                        .build())
                .collect(Collectors.toList());

        return ScenarioStepResponse.builder()
                .sessionId(session.getId())
                .initialBalance(session.getInitialBalance())
                .currentBalance(session.getCurrentBalance())
                .scenarioCode(def.getCode())
                .scenarioTitle(def.getTitle())
                .stepIndex(currentStep)
                .totalSteps(def.getSteps().size())
                .situation(step.getSituation())
                .primaryAsset(def.getPrimaryAsset())
                .currentPrice(currentPrice)
                .recentPrices(recentPrices)
                .simulatedData(true)
                .deterministicEngine(true)
                .currentDrawdownPercent(computeCurrentDrawdownPercent(session))
                .choices(choices)
                .build();
    }

    @Transactional
    public ScenarioDecisionFeedbackResponse submitDecision(Long sessionId, ScenarioDecisionRequest request) {
        return submitDecision(sessionId, request, false);
    }

    @Transactional
    public ScenarioDecisionFeedbackResponse submitDecision(Long sessionId, ScenarioDecisionRequest request, boolean reviewAtEnd) {
        User currentUser = authenticatedUserService.getCurrentUser();
        ScenarioSession session = scenarioSessionRepository.findByIdAndUserId(sessionId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Session introuvable: " + sessionId));

        if (session.getStatus() != ScenarioSessionStatus.IN_PROGRESS) {
            throw new BadRequestException("Cette session n'est plus active (statut: " + session.getStatus() + ").");
        }

        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(session.getScenarioCode())
                .orElseThrow(() -> new ResourceNotFoundException("Scenario introuvable: " + session.getScenarioCode()));

        int currentStep = session.getCurrentStep();
        MarketScenarioCatalog.StepDefinition step = def.getSteps().stream()
                .filter(s -> s.getIndex() == currentStep)
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Toutes les etapes ont deja ete validees. Finalisez via POST /finish."));

        // Validation que le choiceId appartient STRICTEMENT a l'etape courante
        MarketScenarioCatalog.ChoiceDefinition chosen = step.getChoices().stream()
                .filter(c -> c.getId().equalsIgnoreCase(request.getChoiceId()))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Choix invalide : '" + request.getChoiceId() + "' n'appartient pas a l'etape courante " + currentStep));

        BigDecimal executedPrice = PriceEngine.computeTickPrice(session.getSeed(), def.getBasePrice(), def.getTickVolatility(), currentStep);

        // Calcul deterministe du PnL et du risque associes a la decision
        BigDecimal stepPnl = BigDecimal.ZERO;
        BigDecimal riskScore = BigDecimal.ZERO;
        BigDecimal currentBal = session.getCurrentBalance();
        BigDecimal exposureAmount = BigDecimal.ZERO;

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
            // HOLD
            riskScore = chosen.isRuleMet() ? BigDecimal.valueOf(5) : BigDecimal.valueOf(40);
            stepPnl = BigDecimal.ZERO;
        }

        // Persist an educational simulated unit amount derived from the server-side choice.
        BigDecimal simulatedQuantity = executedPrice.signum() > 0
                ? exposureAmount.divide(executedPrice, 8, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(8, RoundingMode.HALF_UP);

        BigDecimal updatedBalance = currentBal.add(stepPnl).setScale(4, RoundingMode.HALF_UP).max(BigDecimal.ZERO);
        session.setCurrentBalance(updatedBalance);
        session.setFinalBalance(updatedBalance);

        ScenarioSessionDecision decisionRecord = ScenarioSessionDecision.builder()
                .stepIndex(currentStep)
                .choiceId(chosen.getId())
                .asset(def.getPrimaryAsset() != null ? def.getPrimaryAsset() : "SIMULATED")
                // No broker is connected: this deterministic simulator does not charge real fees.
                .fees(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                .quantity(simulatedQuantity)
                .executedPrice(executedPrice)
                .resultPnl(stepPnl)
                .riskScoreAtDecision(riskScore)
                .ruleMet(chosen.isRuleMet())
                .decisionTime(LocalDateTime.now())
                .build();

        session.getDecisions().add(decisionRecord);

        boolean liquidated = session.getInitialBalance() != null
                && session.getInitialBalance().compareTo(BigDecimal.ZERO) > 0
                && updatedBalance.compareTo(session.getInitialBalance().multiply(new BigDecimal("0.20"))) <= 0;

        int nextStep = currentStep + 1;
        session.setCurrentStep(nextStep);
        boolean isLastStep = liquidated || nextStep > def.getSteps().size();

        if (liquidated) {
            ScenarioScoringEngine.ScoringResult liqScoring = ScenarioScoringEngine.compute(
                    def, session.getDecisions(), session.getInitialBalance(), updatedBalance);
            session.setStatus(ScenarioSessionStatus.LIQUIDATED);
            session.setCompletedAt(LocalDateTime.now());
            session.setProfitLoss(liqScoring.getProfitLoss());
            session.setRiskScore(liqScoring.getAvgRiskScore());
            session.setFinalScore(liqScoring.getFinalScore());
            session.setFeedback("Compte liquide (>80% de perte) suite a une prise de risque excessive sans protection.");
        }

        BigDecimal currentDrawdown = computeCurrentDrawdownPercent(session);

        scenarioSessionRepository.save(session);
        log.info("Decision #{} sur session #{} enregistree. PnL: {}, Balance: {}",
                chosen.getId(), sessionId, stepPnl, updatedBalance);

        ScenarioDecisionFeedbackResponse feedback = ScenarioDecisionFeedbackResponse.builder()
                .sessionId(session.getId())
                .stepIndex(currentStep)
                .choiceId(chosen.getId())
                .executedPrice(executedPrice)
                .resultPnl(stepPnl)
                .currentBalance(updatedBalance)
                .ruleMet(chosen.isRuleMet())
                .evaluatedRule(chosen.getEvaluatedRule())
                .feedbackMessage(chosen.getExplanation())
                .lessonId(chosen.getLessonId())
                .isLastStep(isLastStep)
                .nextStepIndex(nextStep)
                .currentDrawdownPercent(currentDrawdown)
                .riskScoreAtDecision(riskScore)
                .liquidated(liquidated)
                .build();
        if (!reviewAtEnd) return feedback;

        // Blind mode for the Decision Trial: retain the server-side decision, but
        // reveal neither correctness, PnL, risk nor balance before the final review.
        return ScenarioDecisionFeedbackResponse.builder()
                .sessionId(session.getId())
                .stepIndex(currentStep)
                .choiceId(chosen.getId())
                .feedbackMessage("Décision scellée. Son résultat et son respect du plan seront révélés à la clôture.")
                .reviewDeferred(true)
                .isLastStep(isLastStep)
                .nextStepIndex(nextStep)
                .build();
    }

    @Transactional
    public ScenarioSessionResponse finishSession(Long sessionId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        ScenarioSession session = scenarioSessionRepository.findByIdAndUserId(sessionId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Session introuvable: " + sessionId));

        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(session.getScenarioCode())
                .orElseThrow(() -> new ResourceNotFoundException("Scenario introuvable: " + session.getScenarioCode()));

        // IDEMPOTENCE : si la session est deja cloturee ou liquidee, on retourne directement le resultat sans recalculer
        if (session.getStatus() == ScenarioSessionStatus.COMPLETED || session.getStatus() == ScenarioSessionStatus.LIQUIDATED) {
            log.info("Session #{} deja finalisee ({}), renvoi idempotent", sessionId, session.getStatus());
            return mapSessionToResponse(session, def, currentUser.getId());
        }

        if (session.getStatus() == ScenarioSessionStatus.ABANDONED) {
            throw new ConflictException("Impossible de finaliser la session #" + sessionId + " : elle a ete abandonnee (statut ABANDONED).");
        }

        int playedSteps = session.getDecisions() != null ? session.getDecisions().size() : 0;
        int totalSteps = def.getSteps() != null ? def.getSteps().size() : 0;
        if (playedSteps < totalSteps) {
            throw new ConflictException("Cloture refusee : toutes les etapes du scenario doivent etre jouees avant de finaliser la session ("
                    + playedSteps + "/" + totalSteps + " etapes jouees).");
        }

        ScenarioScoringEngine.ScoringResult scoring = ScenarioScoringEngine.compute(
                def,
                session.getDecisions(),
                session.getInitialBalance(),
                session.getCurrentBalance()
        );

        session.setFinalBalance(session.getCurrentBalance());
        session.setProfitLoss(scoring.getProfitLoss());
        session.setRiskScore(scoring.getAvgRiskScore());
        session.setFinalScore(scoring.getFinalScore());
        session.setStatus(ScenarioSessionStatus.COMPLETED);
        session.setCompletedAt(LocalDateTime.now());
        session.setFeedback(scoring.isPassed() ?
                "Scenario d'application valide avec succes ! Regles appliquees avec rigueur." :
                "Scenario non valide (Score < 70%). Consultez les lecons recommandees et retentez l'exercice.");

        ScenarioSession saved = scenarioSessionRepository.save(session);
        log.info("Session de scenario #{} finalisee par userId={}. Score: {}/100, Statut: {}",
                saved.getId(), currentUser.getId(), scoring.getFinalScore(), saved.getStatus());

        return mapSessionToResponse(saved, def, currentUser.getId());
    }

    @Transactional
    public ScenarioSessionResponse abandonSession(Long sessionId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        ScenarioSession session = scenarioSessionRepository.findByIdAndUserId(sessionId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Session introuvable: " + sessionId));

        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(session.getScenarioCode())
                .orElseThrow(() -> new ResourceNotFoundException("Scenario introuvable: " + session.getScenarioCode()));

        if (session.getStatus() == ScenarioSessionStatus.ABANDONED) {
            return mapSessionToResponse(session, def, currentUser.getId());
        }

        if (session.getStatus() == ScenarioSessionStatus.COMPLETED) {
            throw new ConflictException("Impossible d'abandonner la session #" + sessionId + " : elle est deja terminee.");
        }

        session.setStatus(ScenarioSessionStatus.ABANDONED);
        session.setCompletedAt(LocalDateTime.now());
        session.setFinalBalance(session.getCurrentBalance());
        session.setFinalScore(BigDecimal.ZERO);
        session.setFeedback("Session abandonnee par l'apprenant. Aucun XP attribue.");

        ScenarioSession saved = scenarioSessionRepository.save(session);
        log.info("Session de scenario #{} abandonnee par userId={}", saved.getId(), currentUser.getId());

        return mapSessionToResponse(saved, def, currentUser.getId());
    }

    @Transactional(readOnly = true)
    public ScenarioSessionResponse getSessionResult(Long sessionId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        ScenarioSession session = scenarioSessionRepository.findByIdAndUserId(sessionId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Session introuvable: " + sessionId));

        if (session.getStatus() != ScenarioSessionStatus.COMPLETED && session.getStatus() != ScenarioSessionStatus.LIQUIDATED) {
            throw new ConflictException("La session #" + sessionId + " n'est pas encore terminee. Veuillez la finaliser via POST /finish avant de consulter les resultats.");
        }

        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(session.getScenarioCode())
                .orElseThrow(() -> new ResourceNotFoundException("Scenario introuvable: " + session.getScenarioCode()));

        return mapSessionToResponse(session, def, currentUser.getId());
    }

    @Transactional(readOnly = true)
    public Page<ScenarioSessionResponse> getMySimulationHistory(Pageable pageable) {
        User currentUser = authenticatedUserService.getCurrentUser();
        Page<ScenarioSession> page = scenarioSessionRepository.findByUserIdOrderByStartedAtDesc(currentUser.getId(), pageable);

        return page.map(s -> {
            MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(s.getScenarioCode()).orElse(null);
            return mapSessionToResponse(s, def, currentUser.getId());
        });
    }

    private ScenarioSessionResponse mapSessionToResponse(ScenarioSession session, MarketScenarioCatalog.ScenarioDefinition def, Long userId) {
        Long courseId = null;
        if (def != null) {
            courseId = courseAccessPolicy.resolveTargetCourseForScenario(userId, def).map(Course::getId).orElse(null);
        }

        boolean passed = session.getStatus() == ScenarioSessionStatus.COMPLETED
                && session.getFinalScore() != null
                && session.getFinalScore().compareTo(ScenarioScoringEngine.PASSING_SCORE) >= 0;

        List<ScenarioSession> allForScenario = scenarioSessionRepository.findByUserIdAndScenarioCode(userId, session.getScenarioCode())
                .stream()
                .filter(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED && s.getFinalScore() != null)
                .toList();

        Optional<ScenarioSession> bestSessionOpt = allForScenario.stream()
                .max(Comparator.comparing(ScenarioSession::getFinalScore)
                        .thenComparing(s -> s.getId() != null ? -s.getId() : 0L));

        boolean isBestCompletedSession = passed
                && bestSessionOpt.isPresent()
                && Objects.equals(bestSessionOpt.get().getId(), session.getId());

        int xpEarned = isBestCompletedSession ? XpCalculator.computeScenarioXp(
                session.getFinalScore(),
                def != null ? def.getDifficulty() : null,
                true
        ) : 0;

        // Calcul du score precedent et delta
        List<ScenarioSession> previousSessions = allForScenario.stream()
                .filter(s -> !s.getId().equals(session.getId()))
                .collect(Collectors.toList());

        BigDecimal bestPreviousScore = previousSessions.stream()
                .map(ScenarioSession::getFinalScore)
                .max(BigDecimal::compareTo)
                .orElse(null);

        BigDecimal deltaScore = BigDecimal.ZERO;
        boolean isImprovement = true;
        if (bestPreviousScore != null && session.getFinalScore() != null) {
            deltaScore = session.getFinalScore().subtract(bestPreviousScore);
            isImprovement = deltaScore.compareTo(BigDecimal.ZERO) > 0;
        }

        List<RuleFeedback> feedbacks = Collections.emptyList();
        ScenarioScoringEngine.ScoringResult scoringDetails = null;
        if (def != null && (session.getStatus() == ScenarioSessionStatus.COMPLETED || session.getStatus() == ScenarioSessionStatus.LIQUIDATED)) {
            scoringDetails = ScenarioScoringEngine.compute(
                    def,
                    session.getDecisions() != null ? session.getDecisions() : Collections.emptyList(),
                    session.getInitialBalance(),
                    session.getCurrentBalance());
            feedbacks = scoringDetails.getFeedbacks();
        }

        List<ScenarioSessionResponse.DecisionDetailResponse> decisionDetails = session.getDecisions() != null ?
                session.getDecisions().stream()
                        .map(d -> ScenarioSessionResponse.DecisionDetailResponse.builder()
                                .stepIndex(d.getStepIndex())
                                .choiceId(d.getChoiceId())
                                .asset(d.getAsset())
                                .executedPrice(d.getExecutedPrice())
                                .resultPnl(d.getResultPnl())
                                .riskScoreAtDecision(d.getRiskScoreAtDecision())
                                .ruleMet(d.isRuleMet())
                                .processOutcome(resolveProcessOutcome(d))
                                .verdictMessage(resolveDecisionVerdict(d))
                                .decisionTime(d.getDecisionTime())
                                .build())
                        .collect(Collectors.toList()) : Collections.emptyList();

        BigDecimal pnl = session.getProfitLoss() != null ? session.getProfitLoss() :
                session.getCurrentBalance().subtract(session.getInitialBalance());

        BigDecimal returnPercent = session.getInitialBalance().compareTo(BigDecimal.ZERO) > 0 ?
                pnl.multiply(BigDecimal.valueOf(100)).divide(session.getInitialBalance(), 2, RoundingMode.HALF_UP) : BigDecimal.ZERO;

        return ScenarioSessionResponse.builder()
                .id(session.getId())
                .scenarioCode(session.getScenarioCode())
                .scenarioTitle(def != null ? def.getTitle() : session.getScenarioCode())
                .courseId(courseId)
                .initialBalance(session.getInitialBalance())
                .currentBalance(session.getCurrentBalance())
                .finalBalance(session.getFinalBalance())
                .status(session.getStatus())
                .currentStep(session.getCurrentStep())
                .totalSteps(def != null ? def.getSteps().size() : 0)
                .startedAt(session.getStartedAt())
                .completedAt(session.getCompletedAt())
                .profitLoss(pnl)
                .returnPercent(returnPercent)
                .riskScore(session.getRiskScore())
                .finalScore(session.getFinalScore())
                .disciplineScore(scoringDetails != null ? scoringDetails.getDisciplineScore() : BigDecimal.ZERO)
                .decisionQualityPercent(computeDecisionQualityPercent(session.getDecisions()))
                .riskManagementScore(scoringDetails != null ? scoringDetails.getRiskManagementScore() : BigDecimal.ZERO)
                .pnlScore(scoringDetails != null ? scoringDetails.getPnlScore() : BigDecimal.ZERO)
                .maxDrawdownPercent(scoringDetails != null ? scoringDetails.getMaxDrawdownPercent() : computeCurrentDrawdownPercent(session))
                .scoringFormula(ScenarioScoringEngine.SCORING_FORMULA_SUMMARY)
                .penaltiesApplied(scoringDetails != null ? scoringDetails.getPenaltiesApplied() : Collections.emptyList())
                .whatWentWell(scoringDetails != null ? scoringDetails.getWhatWentWell() : Collections.emptyList())
                .mistakesMade(scoringDetails != null ? scoringDetails.getMistakesMade() : Collections.emptyList())
                .whyExplanation(scoringDetails != null ? scoringDetails.getWhyExplanation() : session.getFeedback())
                .howToImprove(scoringDetails != null ? scoringDetails.getHowToImprove() : Collections.emptyList())
                .passed(passed)
                .xpEarned(xpEarned)
                .bestPreviousScore(bestPreviousScore)
                .deltaScore(deltaScore)
                .isImprovement(isImprovement)
                .feedback(session.getFeedback())
                .feedbacks(feedbacks)
                .decisions(decisionDetails)
                .build();
    }

    private String resolveProcessOutcome(ScenarioSessionDecision decision) {
        if (decision.getResultPnl() == null) return "OUTCOME_PENDING";
        int result = decision.getResultPnl().compareTo(BigDecimal.ZERO);
        if (decision.isRuleMet()) {
            return result > 0 ? "DISCIPLINED_WIN" : result < 0 ? "DISCIPLINED_LOSS" : "DISCIPLINED_FLAT";
        }
        return result > 0 ? "UNDISCIPLINED_WIN" : result < 0 ? "UNDISCIPLINED_LOSS" : "UNDISCIPLINED_FLAT";
    }

    private String resolveDecisionVerdict(ScenarioSessionDecision decision) {
        return switch (resolveProcessOutcome(decision)) {
            case "DISCIPLINED_WIN" -> "Plan respecté, résultat favorable : répétez le processus, sans conclure qu'un gain garantit le prochain.";
            case "DISCIPLINED_LOSS" -> "Plan respecté, résultat défavorable : une perte isolée ne rend pas la décision mauvaise.";
            case "DISCIPLINED_FLAT" -> "Plan respecté, résultat neutre : la patience peut être une décision active.";
            case "UNDISCIPLINED_WIN" -> "Résultat favorable malgré une règle enfreinte : le gain ne valide pas la méthode.";
            case "UNDISCIPLINED_LOSS" -> "Règle enfreinte et résultat défavorable : identifiez le garde-fou qui aurait limité le risque.";
            case "UNDISCIPLINED_FLAT" -> "Résultat neutre malgré une règle enfreinte : le risque pris n'était pas justifié par le résultat.";
            default -> "Le résultat de cette décision n'est pas encore disponible.";
        };
    }

    private BigDecimal computeCurrentDrawdownPercent(ScenarioSession session) {
        if (session == null || session.getInitialBalance() == null || session.getInitialBalance().compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        double bal = session.getInitialBalance().doubleValue();
        double peak = bal;
        double maxDd = 0.0;
        if (session.getDecisions() != null) {
            for (ScenarioSessionDecision d : session.getDecisions()) {
                bal += (d.getResultPnl() != null ? d.getResultPnl().doubleValue() : 0.0);
                if (bal > peak) peak = bal;
                if (peak > 0.0) {
                    double dd = ((peak - bal) / peak) * 100.0;
                    if (dd > maxDd) maxDd = dd;
                }
            }
        }
        return BigDecimal.valueOf(maxDd).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal computeDecisionQualityPercent(List<ScenarioSessionDecision> decisions) {
        if (decisions == null || decisions.isEmpty()) return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        long planAligned = decisions.stream().filter(ScenarioSessionDecision::isRuleMet).count();
        return BigDecimal.valueOf(planAligned).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(decisions.size()), 2, RoundingMode.HALF_UP);
    }

    private ScenarioDefinitionResponse mapCatalogToResponse(MarketScenarioCatalog.ScenarioDefinition def, List<ScenarioSession> userSessions, Long userId) {
        Optional<Course> targetCourse = courseAccessPolicy.resolveTargetCourseForScenario(userId, def);
        Long courseId = targetCourse.map(Course::getId).orElse(null);
        String courseTitle = targetCourse.map(Course::getTitle).orElse(null);

        List<ScenarioSession> sessionsForScenario = userSessions.stream()
                .filter(s -> s.getScenarioCode().equalsIgnoreCase(def.getCode()))
                .collect(Collectors.toList());

        String userStatus = "NOT_STARTED";
        BigDecimal bestScore = null;

        if (sessionsForScenario.stream().anyMatch(s -> s.getStatus() == ScenarioSessionStatus.IN_PROGRESS)) {
            userStatus = "IN_PROGRESS";
        } else if (sessionsForScenario.stream().anyMatch(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED
                && s.getFinalScore() != null && s.getFinalScore().compareTo(ScenarioScoringEngine.PASSING_SCORE) >= 0)) {
            userStatus = "PASSED";
        } else if (sessionsForScenario.stream().anyMatch(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED)) {
            userStatus = "FAILED";
        }

        bestScore = sessionsForScenario.stream()
                .filter(s -> s.getStatus() == ScenarioSessionStatus.COMPLETED && s.getFinalScore() != null)
                .map(ScenarioSession::getFinalScore)
                .max(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);

        Optional<String> lockReasonOpt = courseAccessPolicy.getScenarioLockReason(userId, def);

        return ScenarioDefinitionResponse.builder()
                .code(def.getCode())
                .title(def.getTitle())
                .description(def.getDescription())
                .initialCapital(def.getInitialCapital())
                .difficulty(def.getDifficulty())
                .durationMinutes(def.getDurationMinutes())
                .type(def.getType())
                .skillCategory(def.getSkillCategory())
                .simulatedData(def.isSimulatedData())
                .pathCode(def.getPathCode())
                .courseCode(def.getCourseCode())
                .courseId(courseId)
                .targetCourseTitle(courseTitle)
                .primaryAsset(def.getPrimaryAsset())
                .basePrice(def.getBasePrice())
                .stepsCount(def.getSteps() != null ? def.getSteps().size() : 0)
                .userStatus(userStatus)
                .bestScore(bestScore)
                .unlocked(lockReasonOpt.isEmpty())
                .lockReason(lockReasonOpt.orElse(null))
                .build();
    }
}
