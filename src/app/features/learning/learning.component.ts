import { Component, OnInit, OnDestroy, ElementRef, ViewChild, AfterViewInit, NgZone } from '@angular/core';
import { Router, ActivatedRoute } from '@angular/router';
import { Subject, takeUntil, interval } from 'rxjs';
import { LearningService } from '../../core/services/learning.service';
import { VoiceCopilotService } from '../../core/services/voice-copilot.service';
import { VoiceCopilotResponse, ChartConfig, SimulatorCoachRequest, SimulatorCoachResponse, HighlightStep } from '../../core/models/voice-copilot.model';
import { AuthService } from '../../core/services/auth.service';
import { CoopDuelStateDto, CoopLobbyMode, CoopRoomState, RoomMode } from '../../core/models/trading-room.model';
import {
  LearningPath,
  CourseSummary,
  CourseDetail,
  LessonDetail,
  ResumeResponse,
  MistakeQuestionItem,
  StartQuizResponse,
  QuizResultResponse,
  SubmitQuizAnswer,
  MarketScenario,
  ScenarioStepResponse,
  ScenarioCompletionResponse,
  SkillMasteryItem,
  RecommendationItem,
  CertificateResponse,
  LeaderboardUser,
  WeeklyChallenge,
  UserChallengeStatus,
  UserChallengeSummary,
  ChallengeDuelComparison,
  ChallengeLeaderboardEntry
} from '../../core/models/learning.model';

export interface OrderBookLevel {
  price: number;
  size: number;
  total: number;
  depthPercent: number;
  executedFlash?: boolean;
}

export interface OrderBookData {
  asset: string;
  spread: number;
  spreadPips: number;
  midPrice: number;
  asks: OrderBookLevel[];
  bids: OrderBookLevel[];
  totalBidVolume: number;
  totalAskVolume: number;
  bidPressurePercent: number;
  askPressurePercent: number;
}

const LEARNING_TABS = [
  'overview',
  'course',
  'lesson',
  'quiz',
  'mistakes',
  'simulator',
  'challenges',
  'skills',
  'certificate'
] as const;

type LearningTab = typeof LEARNING_TABS[number];

function isLearningTab(value: unknown): value is LearningTab {
  return typeof value === 'string' && LEARNING_TABS.some(tab => tab === value);
}

@Component({
  selector: 'app-learning',
  templateUrl: './learning.component.html',
  styleUrls: ['./learning.component.scss']
})
export class LearningComponent implements OnInit, OnDestroy, AfterViewInit {
  private destroy$ = new Subject<void>();
  readonly today = new Date();

  // =============================================
  // VOICE COPILOT IA — Propriétés État Global
  // =============================================
  @ViewChild('voiceCopilotCanvas') voiceCopilotCanvasRef!: ElementRef<HTMLCanvasElement>;

  // Panel & états UI
  voiceCopilotOpen = false;
  voiceIsListening = false;
  voiceIsSpeaking = false;
  voiceIsLoading = false;
  voiceLiveTranscript = '';
  voiceErrorMsg = '';

  // Réponse IA
  voiceDisplayText = '';
  voiceSpokenResponse = '';
  voiceHasChart = false;
  voiceChartConfig: ChartConfig | null = null;
  voiceDetectedIntent = '';

  // Chart.js instance
  private chartInstance: any = null;
  private chartJsLoaded = false;

  // Subscriptions Voice
  private voiceListeningSub: any = null;
  private voiceSpeakingSub: any = null;
  private voiceTranscriptSub: any = null;
  private voiceMicErrorSub: any = null;

  // Historique conversations Copilot
  copilotHistory: { role: 'user'|'ai'; text: string; time: string; hasChart?: boolean }[] = [];

  // =============================================
  // SIMULATOR COACH IA (PHASE 2)
  // =============================================
  activeCoachHighlight: string | null = null;
  coachLoading = false;
  coachPlayingVoice = false;
  coachListening = false;
  coachLiveTranscript = '';
  coachExplanationTitle = 'Briefing de Séance';
  coachExplanationText = '';
  coachIsDemoMode = true;
  coachInputQuestion = '';
  coachErrorMsg = '';
  private coachHighlightTimers: any[] = [];

  // =============================================
  // ARENA & CO-OP MULTIJOUEUR (DUO 2J • ESCOUADE 4J)
  // =============================================
  showCoopMode = false;
  preferredCoopMode: CoopLobbyMode = 'DUO';
  preferredCoopScenario: string | null = null;
  currentActiveScenarioCode: string | null = null;
  activeChallengeContext: WeeklyChallenge | null = null;
  selectedChallengeDetail: WeeklyChallenge | null = null;

  // =============================================
  // MISSION PÉDAGOGIQUE & COACH DE LEÇON CONTEXTUEL
  // =============================================
  lessonCoachMessage = '';
  lessonCoachQuestion = '';
  coopRoomState: CoopRoomState | null = null;
  coopDuelState: CoopDuelStateDto | null = null;
  coopCurrentUserId = 0;
  coopImmersive = true;
  showLessonInteractiveMission = true;
  lessonViewMode: 'read' | 'practice' | 'interactive' = 'read';
  lessonMissionHint = '';
  showOverviewBadges = false;

  enterCoopMode(mode: CoopLobbyMode = 'DUO', scenarioCode?: string): void {
    this.preferredCoopMode = mode;
    if (scenarioCode) {
      this.preferredCoopScenario = scenarioCode;
    }
    this.showCoopMode = true;
    this.setTab('challenges');
  }

  exitCoopMode(targetTab: 'challenges' | 'simulator' = 'challenges'): void {
    this.showCoopMode = false;
    this.coopRoomState = null;
    this.coopDuelState = null;
    this.setTab(targetTab);
  }

  previewCoopVictory(): void {
    this.enterCoopMode('DUO');
    this.coopRoomState = {
      eventType: 'GAME_COMPLETED',
      roomId: 'DEMO-VICTORY-ROOM',
      inviteCode: 'VICTORY',
      roomMode: 'DUO',
      maxPlayers: 2,
      connectedCount: 2,
      status: 'COMPLETED',
      scenarioCode: 'COOP_FLASH_CRASH',
      missionName: 'Mission Flash Crash — Sauvez votre Capital',
      asset: 'EUR/USD',
      seed: 42,
      initialCapital: 10000,
      teamCapital: 11420.50,
      currentStep: 3,
      totalSteps: 3,
      currentPrice: 1.0845,
      recentPrices: [1.0820, 1.0810, 1.0790, 1.0830, 1.0845],
      currentStepSituation: 'Mission accomplie : la tempête de liquidité a été traversée avec une gestion rigoureuse du risque.',
      currentDrawdownPercent: 1.8,
      availableChoices: [],
      decisionHistory: [
        {
          decisionId: 'D-1',
          stepIndex: 1,
          choiceId: 'C-1',
          action: 'BUY',
          label: 'Achat d\'anticipation avec Stop-Loss strict à 1.0780',
          traderRationale: 'Cassure technique confirmée au carnet',
          riskManagerDecision: 'APPROVED',
          executedPrice: 1.0810,
          stepPnl: 340,
          ruleMet: true,
          explanation: 'Excellente entrée sur rebond de support.'
        },
        {
          decisionId: 'D-2',
          stepIndex: 2,
          choiceId: 'C-2',
          action: 'HOLD',
          label: 'Maintien de la position sous forte volatilité',
          traderRationale: 'Poursuite de la tendance haussière',
          riskManagerDecision: 'APPROVED',
          executedPrice: 1.0820,
          stepPnl: 480,
          ruleMet: true,
          explanation: 'Patience récompensée et gestion du risque maîtrisée.'
        },
        {
          decisionId: 'D-3',
          stepIndex: 3,
          choiceId: 'C-3',
          action: 'SELL',
          label: 'Prise de profit finale sur objectif institutionnel',
          traderRationale: 'Sortie intégrale avant le communiqué BCE',
          riskManagerDecision: 'APPROVED',
          executedPrice: 1.0845,
          stepPnl: 600,
          ruleMet: true,
          explanation: 'Objectif de gain sécurisé avec succès.'
        }
      ],
      player1: { userId: 1, pseudo: 'Yasmine', role: 'TRADER', ready: true, connected: true },
      player2: { userId: 2, pseudo: 'Trader-Partner', role: 'RISK_MANAGER', ready: true, connected: true },
      players: [
        { userId: 1, pseudo: 'Yasmine', role: 'TRADER', ready: true, connected: true },
        { userId: 2, pseudo: 'Trader-Partner', role: 'RISK_MANAGER', ready: true, connected: true }
      ],
      scoringSummary: {
        finalScore: 92,
        disciplineScore: 95,
        riskManagementScore: 90,
        pnlScore: 91,
        profitLoss: 1420.50,
        returnPercent: 14.2,
        maxDrawdownPercent: 1.8,
        passed: true,
        scoringFormula: 'Score = (Discipline × 40%) + (Risque × 30%) + (PnL × 30%)',
        penaltiesApplied: [],
        whatWentWell: [
          'Excellente synchronisation entre le Trader et le Risk Manager sur chaque acte.',
          'Stop-Loss positionné systématiquement avant chaque engagement de capital.',
          'Prise de profit méthodique dès que l\'objectif de couverture a été atteint.'
        ],
        mistakesMade: [],
        whyExplanation: 'Votre binôme a fait preuve d\'une rigueur exemplaire, digne d\'un desk de trading institutionnel professionnel.',
        howToImprove: [
          'Sur les prochaines sessions, essayez d\'optimiser le timing de sortie de quelques secondes pour réduire le spread payé au marché.'
        ]
      },
      recentChat: [],
      timestamp: new Date().toISOString()
    };
    this.showToast('🏆 Démonstration activée : Écran de Victoire d\'Équipe !');
  }

  revealLessonHint(): void {
    this.lessonMissionHint = 'Indice : Surveillez l\'écart entre le meilleur Bid (acheteur) et le meilleur Ask (vendeur). Un ordre au marché trop volumineux consomme plusieurs niveaux du carnet (slippage).';
  }

  // =============================================
  // CARNET D'ORDRES LEVEL 2 (ORDER BOOK / DOM)
  // =============================================
  showOrderBook = true;
  orderBook: OrderBookData | null = null;
  lastOrderBookAction: 'BUY' | 'SELL' | 'WAIT' | null = null;
  orderBookExecutionToast = '';
  private orderBookFlashTimer: any = null;

  // State Navigation Tab
  activeTab: LearningTab = 'overview';

  // Global UI States
  loading = false;
  errorMessage = '';
  successToast = '';

  // Resume & Paths (Écran A)
  resumeData: ResumeResponse | null = null;
  paths: LearningPath[] = [];
  selectedPath: LearningPath | null = null;
  userProgress: any = null;
  userBadges: string[] = [];

  // Course Detail & Checklist (Écran B)
  selectedCourse: CourseDetail | null = null;
  coursesOfCurrentPath: CourseSummary[] = [];

  // Lesson Reader (Écran C)
  selectedLesson: LessonDetail | null = null;
  completingLesson = false;

  // Quiz Runner (Écran D)
  private readonly LAST_ATTEMPT_KEY = 'tradex_last_quiz_attempt_id';
  quizSession: StartQuizResponse | null = null;
  userQuizAnswers: { [questionId: number]: string } = {};
  quizTimeRemaining = 0; // seconds
  quizTimeDisplay = '00:00';
  quizSubmitting = false;
  quizResult: QuizResultResponse | null = null;
  quizHistory: any[] = [];
  historyLoading = false;
  historyError = '';

  // Mistakes Review (Écran E)
  mistakesList: MistakeQuestionItem[] = [];
  mistakesLoading = false;
  mistakesError = '';
  attemptResultLoading = false;
  attemptResultError = '';
  selectedAttemptResult: QuizResultResponse | null = null;

  // Market Simulator & Exercises (Écran F)
  simulatorSubTab: 'scenarios' | 'strategies' | 'exercises' | 'history' = 'scenarios';
  strategyMode: 'dca' | 'risk_reward' = 'dca';

  // --- DCA Strategy Simulator ---
  dcaCapital = 6000;
  dcaMonthly = 250;
  dcaMonths = 24;
  dcaAsset = 'SP500';
  dcaScenario = 'bull_volatile';
  dcaResults: {
    totalInvested: number;
    dcaFinalValue: number;
    lumpSumFinalValue: number;
    dcaPru: number;
    lumpSumPru: number;
    dcaGainPercent: number;
    lumpSumGainPercent: number;
    dcaMaxDrawdown: number;
    lumpSumMaxDrawdown: number;
    chartPoints: { month: number; dcaVal: number; lumpVal: number; invested: number }[];
  } | null = null;

  // --- Risk/Reward & Position Sizing Calculator ---
  rrCapital = 25000;
  rrRiskPercent = 1.0;
  rrEntryPrice = 100.0;
  rrStopLoss = 96.0;
  rrTakeProfit = 110.0;
  rrWinRate = 50;
  rrDirection: 'LONG' | 'SHORT' = 'LONG';
  rrErrorMessage = '';
  rrResults: {
    maxRiskAmount: number;
    riskPerShare: number;
    positionSize: number;
    totalPositionValue: number;
    potentialGainAmount: number;
    ratio: number;
    expectancyPerTrade: number;
    monteCarloTrades: { tradeNo: number; outcome: 'WIN' | 'LOSS'; pnl: number; balance: number }[];
    monteCarloRuns: number;
    monteCarloTradesPerRun: number;
    probabilityOfProfit: number;
    averageFinalBalance: number;
    worstMaxDrawdownPercent: number;
  } | null = null;

  // --- Interactive Practical Exercises ---
  practicalExercises = [
    { id: 1, code: 'POSITION_SIZING_01', title: 'Calcul de Position Sizing & Money Management', difficulty: 'Intermédiaire', category: 'RISK_MANAGEMENT', scenario: 'Capital de 50 000 €, risque maximal de 1,5 %, entrée NVIDIA à 120 € et stop-loss à 114 €.', question: 'Combien d’actions entières peut-on acheter sans dépasser le budget de risque ?', unit: 'actions', xpAwarded: 0, explanation: '', userAnswer: null as number | null, isSubmitted: false, isCorrect: false, isSubmitting: false, feedbackMessage: '' },
    { id: 2, code: 'RISK_REWARD_01', title: 'Calcul du Ratio Risk / Reward & Seuil de Rentabilité', difficulty: 'Débutant', category: 'TECHNICAL_ANALYSIS', scenario: 'Position longue EUR/USD à 1,0820, stop-loss à 1,0780 et take-profit à 1,0940.', question: 'Quel est le multiplicateur rendement/risque ?', unit: 'R', xpAwarded: 0, explanation: '', userAnswer: null as number | null, isSubmitted: false, isCorrect: false, isSubmitting: false, feedbackMessage: '' },
    { id: 3, code: 'ORDER_BOOK_VWAP_01', title: 'Absorption du Carnet d’Ordres & Slippage Réel', difficulty: 'Avancé', category: 'MARKET_BASICS', scenario: 'Un achat au marché de 1 500 actions consomme 500 actions à 100 €, 500 à 100,50 € et 500 à 101 €.', question: 'Quel est le prix moyen pondéré d’exécution (VWAP) ?', unit: '€', xpAwarded: 0, explanation: '', userAnswer: null as number | null, isSubmitted: false, isCorrect: false, isSubmitting: false, feedbackMessage: '' }
  ];

  // Matrice Comparative des Actifs Financiers (Enrichissement du cours des Actifs)
  selectedAssetCategory: 'ALL' | 'EQUITIES' | 'BONDS' | 'COMMODITIES' | 'FOREX' | 'CRYPTO' = 'ALL';
  showAssetMatrix = false;
  assetClassesCatalog = [
    {
      code: 'EQUITIES',
      name: 'Actions d\'Entreprises (Equities)',
      type: 'Titre de Propriété',
      riskLevel: 'Modéré à Élevé (3/5)',
      expectedReturn: '7% à 10% / an (historique)',
      liquidity: 'Très Forte (Bourses mondiales)',
      tradingHours: 'Heures de Bourse (ex: 9h00 - 17h30)',
      advantages: 'Participation aux bénéfices (dividendes), appréciation du capital, liquidité immédiate.',
      risks: 'Volatilité des marchés, risque économique sectoriel, faillite d\'entreprise.',
      instrumentExamples: 'NVIDIA, Apple, LVMH, ETF S&P 500'
    },
    {
      code: 'BONDS',
      name: 'Obligations (Fixed Income)',
      type: 'Titre de Créance',
      riskLevel: 'Faible à Modéré (1 à 2/5)',
      expectedReturn: '3% à 5% / an (coupons)',
      liquidity: 'Forte (Marché de gré à gré OTC)',
      tradingHours: 'Séances interbancaires (9h00 - 18h00)',
      advantages: 'Régularité des coupons, remboursement du nominal à échéance, amortisseur en cas de krach action.',
      risks: 'Sensibilité aux taux d\'intérêt (duration), inflation qui érode le rendement réel, risque de défaut de l\'émetteur.',
      instrumentExamples: 'Bons du Trésor US (10Y T-Note), OAT France, Bunds allemands'
    },
    {
      code: 'COMMODITIES',
      name: 'Matières Premières (Commodities)',
      type: 'Actif Réel & Contrats Futures',
      riskLevel: 'Modéré à Élevé (3 à 4/5)',
      expectedReturn: 'Cycles cycliques / Protection inflation',
      liquidity: 'Élevée sur Futures (CME, ICE)',
      tradingHours: 'Quasi-continu 23h/24 (Dimanche au Vendredi)',
      advantages: 'Excellente couverture contre les chocs d\'inflation et crises géopolitiques, décorrélé des actions.',
      risks: 'Contango / Backwardation lors du roulement des contrats (roll cost), forte dépendance géopolitique.',
      instrumentExamples: 'Or physique / XAUUSD, Pétrole Brent, Cuivre, Blé'
    },
    {
      code: 'FOREX',
      name: 'Marché des Devises (Forex)',
      type: 'Parités Monétaires',
      riskLevel: 'Élevé avec effet de levier (4/5)',
      expectedReturn: 'Spéculation & Différentiels de taux',
      liquidity: 'Marché le plus liquide au monde (7 500 Md$/j)',
      tradingHours: '24h/24 du Dimanche 23h au Vendredi 23h',
      advantages: 'Exécution instantanée, zéro commission sur les spreads institutionnels, opportunités haussières et baissières.',
      risks: 'Effet de levier dangereux, interventions surprises des banques centrales, risque de slippage lors des annonces.',
      instrumentExamples: 'EUR/USD, USD/JPY, GBP/USD'
    },
    {
      code: 'CRYPTO',
      name: 'Crypto-Actifs & Finance Numérique',
      type: 'Actif Numérique Décentralisé',
      riskLevel: 'Très Élevé (5/5)',
      expectedReturn: 'Asymétrique / Forte croissance',
      liquidity: 'Élevée sur plateformes mondiales',
      tradingHours: 'Cotation continue 24h/24, 7j/7, 365j/an',
      advantages: 'Innovation technologique, réserve de valeur numérique décentralisée (Bitcoin), écosystèmes DeFi et Smart Contracts (Ethereum).',
      risks: 'Volatilité extrême (drawdowns de -70% possibles), risque technologique et de conservation, évolutions réglementaires.',
      instrumentExamples: 'Bitcoin (BTC), Ethereum (ETH), Solana (SOL)'
    }
  ];

  scenariosList: MarketScenario[] = [];
  exercisesList: MarketScenario[] = [];
  simulationHistory: any[] = [];
  currentScenarioSessionId: number | null = null;
  currentScenarioBalance: number = 100000;
  currentScenarioStep: ScenarioStepResponse | null = null;
  lastDecisionFeedback: any = null;
  scenarioLoading = false;
  scenarioSubmitting = false;
  scenarioCompletion: any = null;
  selectedChoiceId: string | null = null;

  // Challenges (Quotidiens, Hebdomadaires, Duels & Thématiques)
  challengesList: WeeklyChallenge[] = [];
  myChallengesList: UserChallengeStatus[] = [];
  challengeSummary: UserChallengeSummary | null = null;
  challengeCategoryFilter: 'ALL' | 'DAILY' | 'WEEKLY' | 'DUEL' | 'THEMATIC' = 'ALL';
  selectedChallenge: WeeklyChallenge | null = null;
  challengeLeaderboard: ChallengeLeaderboardEntry[] = [];
  challengeLeaderboardLoading = false;
  selectedDuel: ChallengeDuelComparison | null = null;
  duelLoading = false;

  // Skills & Recommendations (Écran G)
  skillsList: SkillMasteryItem[] = [];
  skillsError = '';
  recommendationsList: RecommendationItem[] = [];
  recommendationsLoading = false;
  recommendationsError = '';

  // Mentor Chatbot IA (Écran G & Widget Flottant)
  mentorMessages: { sender: 'user' | 'mentor'; text: string; time: string; persona?: string }[] = [
    {
      sender: 'mentor',
      text: 'Bonjour ! Je suis votre Mentor IA TradeX Pro. Je m\'appuie sur votre diagnostic réel, vos résultats de quiz/simulations et le contexte de votre séance. Posez-moi une question technique, demandez votre bilan ou un calcul de taille de position.',
      time: 'Maintenant'
    }
  ];
  mentorFollowUps: string[] = [
    'Fais le bilan complet de mon profil et mes scores',
    'Calcule ma taille de position avec 10000€, 1.5% risque, entrée 120, stop 114',
    'Explique le carnet d\'ordres, le spread et le slippage'
  ];
  mentorInput = '';
  mentorLoading = false;
  currentTraderPersona = '';
  @ViewChild('mentorChatStream') mentorChatStream?: ElementRef<HTMLDivElement>;

  // Certificate, Leaderboard & Verification (Écran H)
  certificateData: CertificateResponse | null = null;
  certificateUnlocked = false;
  showSpecimenPreview = false;
  leaderboardList: LeaderboardUser[] = [];
  verifyCodeInput = '';
  verificationResult: CertificateResponse | null = null;
  verifyingCertificate = false;
  verificationMessage = '';
  isAdminPreview = false;

  constructor(
    private learningService: LearningService,
    public authService: AuthService,
    private router: Router,
    private route: ActivatedRoute,
    public voiceCopilotService: VoiceCopilotService,
    private ngZone: NgZone
  ) {}

  ngOnInit(): void {
    const previewMode = this.route.snapshot.queryParams['preview'] === 'student';
    if (this.authService.isAdmin() && !previewMode) {
      this.router.navigate(['/admin']);
      return;
    }
    this.isAdminPreview = this.authService.isAdmin() && previewMode;
    this.authService.currentUser$.pipe(takeUntil(this.destroy$)).subscribe(u => {
      this.coopCurrentUserId = u?.id ?? 0;
    });

    this.loadInitialData();
    this.runDcaSimulation();
    this.runRiskRewardCalculation();
    this.loadPracticalExerciseProgress();

    // Param route query tab & attemptId support (restores state on refresh or post-login returnUrl)
    this.route.queryParams.pipe(takeUntil(this.destroy$)).subscribe(params => {
      const requestedTab = params['tab'];
      const requestedView = params['view'];
      const rawAttemptId = params['attemptId'] || (requestedTab === 'quiz' ? sessionStorage.getItem(this.LAST_ATTEMPT_KEY) : null);
      const parsedAttemptId = rawAttemptId ? Number(rawAttemptId) : NaN;

      if (requestedTab === 'coop' || requestedTab === 'squad' || requestedTab === 'duel') {
        this.enterCoopMode(requestedTab === 'squad' ? 'SQUAD' : (requestedTab === 'duel' ? 'DUEL' : 'DUO'));
      } else if (requestedTab === 'trading-room') {
        if (requestedView === 'coop') {
          this.enterCoopMode(this.preferredCoopMode);
        } else if (requestedView === 'challenges' || requestedView === 'leaderboard') {
          this.showCoopMode = false;
          this.setTab('challenges', false);
        } else {
          this.setTab('simulator', false);
        }
      } else if (isLearningTab(requestedTab) && requestedTab !== this.activeTab) {
        if (requestedTab === 'challenges') {
          this.showCoopMode = false;
        }
        this.setTab(requestedTab, false);
      }

      if (!Number.isNaN(parsedAttemptId) && parsedAttemptId > 0) {
        if (requestedTab === 'quiz' && !this.quizSession && this.quizResult?.attemptId !== parsedAttemptId) {
          this.viewQuizAttemptResult(parsedAttemptId, false, false);
        } else if (requestedTab === 'mistakes' && params['attemptId'] && this.selectedAttemptResult?.attemptId !== parsedAttemptId) {
          this.viewQuizAttemptResult(parsedAttemptId, true, false);
        }
      }
    });

    // Compatibilité des liens existants par fragment (#simulator, #challenges, #certifications)
    this.route.fragment.pipe(takeUntil(this.destroy$)).subscribe(fragment => {
      if (!fragment) return;
      if (fragment === 'simulator') {
        this.setTab('simulator', false);
      } else if (fragment === 'challenges') {
        this.setTab('challenges', false);
      } else if (fragment === 'certifications') {
        this.setTab('certificate', false);
      } else if (fragment === 'coop') {
        this.enterCoopMode('DUO');
      } else if (fragment === 'squad') {
        this.enterCoopMode('SQUAD');
      } else if (fragment === 'duel') {
        this.enterCoopMode('DUEL');
      }
    });

    // Quiz & Challenge live countdown ticker
    interval(1000).pipe(takeUntil(this.destroy$)).subscribe(() => {
      if (this.quizSession && this.quizTimeRemaining > 0 && !this.quizResult) {
        this.quizTimeRemaining--;
        this.updateQuizTimeDisplay();
        if (this.quizTimeRemaining <= 0) {
          this.submitQuiz(true); // Auto-submit on expiration
        }
      }
      if (this.activeTab === 'challenges' && !this.showCoopMode && this.challengesList.length) {
        for (const ch of this.challengesList) {
          if (ch.secondsRemaining && ch.secondsRemaining > 0) {
            ch.secondsRemaining--;
          }
        }
      }
    });
  }

  ngAfterViewInit(): void {
    // Subscriptions aux observables du VoiceCopilotService
    this.voiceListeningSub = this.voiceCopilotService.isListening$.subscribe(v => {
      this.voiceIsListening = v;
      if (!v) this.coachListening = false;
    });
    this.voiceSpeakingSub = this.voiceCopilotService.isSpeaking$.subscribe(v => {
      this.voiceIsSpeaking = v;
    });
    this.voiceTranscriptSub = this.voiceCopilotService.liveTranscript$.subscribe(v => {
      this.voiceLiveTranscript = v;
      if (this.coachListening) {
        this.coachLiveTranscript = v;
      }
    });
    this.voiceMicErrorSub = this.voiceCopilotService.micError$.subscribe(msg => {
      this.coachListening = false;
      this.voiceIsListening = false;
      this.coachErrorMsg = msg;
      this.voiceErrorMsg = msg;
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    // Nettoyage VoiceCopilot
    this.voiceCopilotService.stopListening();
    this.voiceCopilotService.stopSpeaking();
    if (this.orderBookFlashTimer) clearTimeout(this.orderBookFlashTimer);
    if (this.voiceListeningSub) this.voiceListeningSub.unsubscribe();
    if (this.voiceSpeakingSub) this.voiceSpeakingSub.unsubscribe();
    if (this.voiceTranscriptSub) this.voiceTranscriptSub.unsubscribe();
    if (this.voiceMicErrorSub) this.voiceMicErrorSub.unsubscribe();
    this.destroyChart();
  }

  private buildSimulatorCoachContext(
    action: 'BRIEFING' | 'EXPLAIN_CHART' | 'ASK' | 'DECISION_FEEDBACK',
    userQuestion?: string,
    decisionChoiceLabel?: string,
    feedbackData?: any
  ): SimulatorCoachRequest {
    const step = this.currentScenarioStep!;
    const lastFb = feedbackData || this.lastDecisionFeedback;
    const chartSummary = `${step.scenarioTitle || 'Simulation'} | Actif ${step.primaryAsset} @ ${step.currentPrice} | Étape ${step.stepIndex}/${step.totalSteps}`;
    return {
      action,
      scenarioCode: this.currentActiveScenarioCode || this.scenarioCompletion?.scenarioCode || undefined,
      competitionMode: !!this.activeChallengeContext,
      asset: step.primaryAsset,
      currentPrice: step.currentPrice,
      stepIndex: step.stepIndex,
      totalSteps: step.totalSteps,
      situation: step.situation,
      userQuestion,
      capital: lastFb?.currentBalance ?? this.currentScenarioBalance,
      riskScore: lastFb?.riskScore,
      pnl: lastFb?.resultPnl,
      learnerDecision: decisionChoiceLabel || lastFb?.chosenLabel,
      decisionOutcome: lastFb?.feedbackMessage,
      chartSummary
    };
  }

  private applySimulatorCoachResponse(res: any): void {
    this.coachLoading = false;
    if (res?.data) {
      this.coachErrorMsg = '';
      this.coachExplanationText = res.data.display_text;
      this.coachIsDemoMode = !!(res.data.fallback_used ?? res.data.is_demo_mode);
      this.coachPlayingVoice = true;
      this.voiceCopilotService.speak(res.data.spoken_response, () => {
        this.coachPlayingVoice = false;
      });
      if (res.data.highlight_sequence) {
        this.runHighlightSequence(res.data.highlight_sequence);
      }
    }
  }

  // =============================================
  // SIMULATOR COACH IA (PHASE 2 — Méthodes)
  // =============================================
  listenStepBriefing(): void {
    if (!this.currentScenarioStep) return;
    this.stopCoachVoice();
    this.coachErrorMsg = '';
    this.coachLoading = true;
    this.coachExplanationTitle = `Briefing de Séance — Étape ${this.currentScenarioStep.stepIndex}/${this.currentScenarioStep.totalSteps}`;

    const req = this.buildSimulatorCoachContext('BRIEFING');
    this.voiceCopilotService.askSimulatorCoach(req).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => this.applySimulatorCoachResponse(res),
      error: () => {
        this.coachLoading = false;
        this.coachErrorMsg = 'Impossible de joindre le Coach IA.';
      }
    });
  }

  explainCurrentChart(): void {
    if (!this.currentScenarioStep) return;
    this.stopCoachVoice();
    this.coachErrorMsg = '';
    this.coachLoading = true;
    this.coachExplanationTitle = 'Analyse Pédagogique du Graphique';

    const req = this.buildSimulatorCoachContext('EXPLAIN_CHART');
    this.voiceCopilotService.askSimulatorCoach(req).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => this.applySimulatorCoachResponse(res),
      error: () => {
        this.coachLoading = false;
        this.coachErrorMsg = 'Impossible de joindre le Coach IA.';
      }
    });
  }

  startCoachVoiceInput(): void {
    if (this.coachListening) {
      this.voiceCopilotService.stopListening();
      this.coachListening = false;
      return;
    }

    this.stopCoachVoice();
    this.coachErrorMsg = '';
    this.coachListening = true;
    this.coachLiveTranscript = '';

    this.voiceCopilotService.startListening(
      (finalTranscript: string) => {
        this.ngZone.run(() => {
          this.coachListening = false;
          this.coachInputQuestion = finalTranscript;
          this.submitCoachQuestion(finalTranscript);
        });
      },
      (errMsg: string) => {
        this.ngZone.run(() => {
          this.coachListening = false;
          this.coachErrorMsg = errMsg;
        });
      }
    );
  }

  submitCoachQuestion(query?: string): void {
    const q = (query || this.coachInputQuestion).trim();
    if (!q || !this.currentScenarioStep) return;

    this.stopCoachVoice();
    this.coachErrorMsg = '';
    this.coachLoading = true;
    this.coachExplanationTitle = `Question : "${q}"`;
    this.coachInputQuestion = '';

    const req = this.buildSimulatorCoachContext('ASK', q);
    this.voiceCopilotService.askSimulatorCoach(req).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => this.applySimulatorCoachResponse(res),
      error: () => {
        this.coachLoading = false;
        this.coachErrorMsg = 'Impossible de joindre le Coach IA.';
      }
    });
  }

  private reactToLearnerDecision(choiceLabel: string, feedbackData: any): void {
    if (!this.currentScenarioStep) return;
    this.coachExplanationTitle = `Analyse de votre décision — Étape ${this.currentScenarioStep.stepIndex}`;
    const req = this.buildSimulatorCoachContext('DECISION_FEEDBACK', undefined, choiceLabel, feedbackData);
    this.voiceCopilotService.askSimulatorCoach(req).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res?.data) {
          this.coachExplanationText = res.data.display_text;
          this.coachIsDemoMode = !!(res.data.fallback_used ?? res.data.is_demo_mode);
        }
      }
    });
  }

  stopCoachVoice(): void {
    this.voiceCopilotService.stopSpeaking();
    this.voiceCopilotService.stopListening();
    this.coachPlayingVoice = false;
    this.coachListening = false;
    this.clearCoachHighlight();
  }

  runHighlightSequence(seq: HighlightStep[]): void {
    this.clearCoachHighlight();
    if (!seq || !seq.length) return;

    let delay = 0;
    for (const step of seq) {
      const t = setTimeout(() => {
        this.activeCoachHighlight = step.target;
      }, delay);
      this.coachHighlightTimers.push(t);
      delay += (step.durationMs || 3500);
    }

    const endT = setTimeout(() => {
      this.activeCoachHighlight = null;
    }, delay);
    this.coachHighlightTimers.push(endT);
  }

  clearCoachHighlight(): void {
    this.activeCoachHighlight = null;
    if (this.coachHighlightTimers.length) {
      for (const t of this.coachHighlightTimers) {
        clearTimeout(t);
      }
      this.coachHighlightTimers = [];
    }
  }
  // =============================================
  // VOICE COPILOT IA — Méthodes
  // =============================================

  toggleVoiceCopilot(): void {
    this.voiceCopilotOpen = !this.voiceCopilotOpen;
    if (this.voiceCopilotOpen && this.copilotHistory.length === 0) {
      this.copilotHistory.push({
        role: 'ai',
        text: 'Bonjour Trader. Je suis votre Voice Copilot TradeX. Posez-moi une question vocale ou choisissez un scénario rapide ci-dessous.',
        time: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
      });
    }
  }

  startVoiceInput(): void {
    if (this.voiceIsListening) {
      this.voiceCopilotService.stopListening();
      return;
    }
    this.voiceErrorMsg = '';
    this.voiceLiveTranscript = '';

    if (!this.voiceCopilotService.isSpeechRecognitionSupported()) {
      this.voiceErrorMsg = 'Votre navigateur ne supporte pas la reconnaissance vocale. Utilisez Chrome ou Edge.';
      return;
    }

    this.voiceCopilotService.startListening((finalTranscript: string) => {
      this.ngZone.run(() => {
        this.processVoiceQuery(finalTranscript);
      });
    });
  }

  sendVoiceQuickPrompt(prompt: string): void {
    this.voiceCopilotService.stopSpeaking();
    this.voiceCopilotService.stopListening();
    this.processVoiceQuery(prompt);
  }

  private processVoiceQuery(query: string): void {
    if (!query.trim()) return;
    this.voiceIsLoading = true;
    this.voiceErrorMsg = '';

    const timeStr = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    this.copilotHistory.push({ role: 'user', text: query, time: timeStr });

    this.voiceCopilotService.askVoiceCopilot(query).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.voiceIsLoading = false;
        if (res.success && res.data) {
          const data = res.data;
          this.voiceDisplayText = data.displayText || data.spokenResponse;
          this.voiceSpokenResponse = data.spokenResponse;
          this.voiceHasChart = data.hasChart;
          this.voiceChartConfig = data.chartConfig || null;
          this.voiceDetectedIntent = data.detectedIntent || '';

          this.copilotHistory.push({
            role: 'ai',
            text: data.displayText || data.spokenResponse,
            time: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
            hasChart: data.hasChart
          });

          // TTS : lire la réponse vocale
          setTimeout(() => {
            this.voiceCopilotService.speak(data.spokenResponse);
          }, 200);

          // Rendu graphique Chart.js
          if (data.hasChart && data.chartConfig) {
            setTimeout(() => this.renderChart(data.chartConfig!), 400);
          } else {
            this.destroyChart();
          }
        }
      },
      error: () => {
        this.voiceIsLoading = false;
        this.voiceErrorMsg = 'Erreur de connexion. Vérifiez le backend.';
      }
    });
  }

  private async renderChart(config: ChartConfig): Promise<void> {
    // Chargement dynamique de Chart.js si pas encore fait
    if (!this.chartJsLoaded) {
      try {
        const ChartModule = await import('chart.js/auto');
        (window as any)._ChartJS = ChartModule.default || ChartModule;
        this.chartJsLoaded = true;
      } catch (e) {
        console.error('Chart.js non disponible:', e);
        return;
      }
    }

    const Chart = (window as any)._ChartJS;
    if (!Chart) return;

    // Attendre que le canvas soit rendu dans le DOM
    setTimeout(() => {
      const canvas = document.getElementById('voiceCopilotCanvas') as HTMLCanvasElement;
      if (!canvas) return;

      this.destroyChart();
      const ctx = canvas.getContext('2d');
      if (!ctx) return;

      const palette = ['#089981', '#c7cbd1', '#f59e0b', '#f23645', '#94a3b8'];

      const datasets = config.datasets.map((ds, i) => ({
        label: ds.label,
        data: ds.data,
        backgroundColor: ds.backgroundColor || (config.type === 'line'
          ? 'rgba(8, 153, 129, 0.14)'
          : palette.map((_, idx) => idx % 2 === 0 ? 'rgba(8, 153, 129, 0.72)' : 'rgba(199, 203, 209, 0.55)')),
        borderColor: ds.borderColor || palette[i % palette.length],
        borderWidth: ds.borderWidth ?? 2,
        fill: ds.fill ?? (config.type === 'line'),
        tension: ds.tension ?? 0.35,
        pointRadius: config.type === 'line' ? 3 : 0,
        pointHoverRadius: 5,
      }));

      this.chartInstance = new Chart(ctx, {
        type: config.type,
        data: { labels: config.labels, datasets },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          animation: { duration: 350, easing: 'easeOutQuart' },
          plugins: {
            legend: {
              display: true,
              labels: { color: '#c7cbd1', font: { family: "'Inter', sans-serif", size: 11 }, padding: 14 }
            },
            title: {
              display: true,
              text: config.title,
              color: '#f1f5f9',
              font: { family: "'Inter', sans-serif", size: 13, weight: 'bold' },
              padding: { bottom: 14 }
            }
          },
          scales: config.type === 'pie' || config.type === 'doughnut' ? {} : {
            x: {
              grid: { color: 'rgba(255,255,255,0.05)' },
              ticks: { color: '#64748b', font: { size: 10 } }
            },
            y: {
              grid: { color: 'rgba(255,255,255,0.05)' },
              ticks: { color: '#64748b', font: { size: 10 } }
            }
          }
        }
      });
    }, 50);
  }

  private destroyChart(): void {
    if (this.chartInstance) {
      try { this.chartInstance.destroy(); } catch (e) {}
      this.chartInstance = null;
    }
  }

  stopVoiceCopilot(): void {
    this.voiceCopilotService.stopSpeaking();
    this.voiceCopilotService.stopListening();
  }

  clearCopilotHistory(): void {
    this.copilotHistory = [];
    this.voiceDisplayText = '';
    this.voiceHasChart = false;
    this.voiceChartConfig = null;
    this.destroyChart();
  }

  setTab(tab: unknown, syncUrl = true): void {
    if (tab === 'coop' || tab === 'squad') {
      this.enterCoopMode(tab === 'squad' ? 'SQUAD' : 'DUO');
      return;
    }

    if (tab === 'trading-room') {
      this.setTab('simulator', syncUrl);
      return;
    }

    if (!isLearningTab(tab)) return;

    this.errorMessage = '';
    if (tab !== 'challenges') {
      this.showCoopMode = false;
    }

    this.activeTab = tab;

    if (syncUrl) {
      let attemptIdToKeep: number | null = null;
      if (tab === 'quiz' && this.quizResult?.attemptId && !this.quizSession) {
        attemptIdToKeep = this.quizResult.attemptId;
      } else if (tab === 'mistakes') {
        attemptIdToKeep = this.selectedAttemptResult?.attemptId || this.quizResult?.attemptId || null;
      }
      this.router.navigate([], {
        relativeTo: this.route,
        queryParams: {
          tab: this.showCoopMode ? 'coop' : tab,
          view: null,
          attemptId: attemptIdToKeep
        },
        queryParamsHandling: 'merge',
        replaceUrl: true
      });
    }

    if (tab === 'overview') {
      this.loadInitialData();
      this.loadUserProgressAndBadges();
    } else if (tab === 'mistakes') {
      if (!this.selectedAttemptResult && this.quizResult?.attemptId) {
        this.selectedAttemptResult = this.quizResult;
      } else if (!this.selectedAttemptResult) {
        const savedAttemptId = Number(sessionStorage.getItem(this.LAST_ATTEMPT_KEY));
        if (!Number.isNaN(savedAttemptId) && savedAttemptId > 0) {
          this.viewQuizAttemptResult(savedAttemptId, true, false);
        }
      }
      this.loadMistakes();
      this.loadQuizHistory();
    } else if (tab === 'simulator') {
      this.loadSimulatorScenarios();
      this.loadSimulatorExercises();
      this.loadSimulationHistory();
    } else if (tab === 'challenges') {
      this.loadChallengesTab();
      this.loadLeaderboardOnly();
    } else if (tab === 'skills') {
      this.loadSkillsAndRecommendations();
    } else if (tab === 'certificate') {
      this.loadCertificateAndLeaderboard();
    }
  }

  showToast(msg: string): void {
    this.successToast = msg;
    setTimeout(() => {
      this.successToast = '';
    }, 4500);
  }

  // ==========================================
  // 1. ÉCRAN A : ACCUEIL, REPRISE & PARCOURS
  // ==========================================
  loadInitialData(): void {
    this.loading = true;

    // 1. Reprise intelligente
    this.loadResume();

    // 2. Progression & Badges
    this.loadUserProgressAndBadges();

    // 3. Recommandations adaptatives
    this.recommendationsLoading = true;
    this.recommendationsError = '';
    this.learningService.getRecommendations().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.recommendationsLoading = false;
        this.recommendationsList = res.success ? this.mapRecommendations(res.data || []) : [];
      },
      error: () => {
        this.recommendationsLoading = false;
        this.recommendationsList = [];
        this.recommendationsError = 'Les recommandations sont momentanément indisponibles.';
      }
    });

    // 4. Défis de la semaine
    this.learningService.getChallenges().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res.success && res.data) this.challengesList = res.data;
      },
      error: () => {}
    });

    // 5. Certificat du parcours
    // 6. Exercices pratiques et scénarios
    this.loadSimulatorExercises();
    this.loadSimulatorScenarios();

    // 7. Liste des parcours
    this.learningService.getPaths().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.loading = false;
        if (res.success && res.data) {
          this.paths = res.data.map((p: any) => ({
            ...p,
            isEnrolled: !!(p.enrolled ?? p.isEnrolled)
          }));
          if (this.paths.length > 0 && !this.selectedPath) {
            this.selectedPath = this.paths.find(p => p.isEnrolled) || this.paths[0];
          }
          if (this.selectedPath) this.loadCertificateForPath(this.selectedPath.id);
        }
      },
      error: err => {
        this.loading = false;
        this.errorMessage = err.error?.message || 'Erreur de chargement des parcours.';
      }
    });
  }

  private loadResume(): void {
    this.resumeData = null;
    this.learningService.getResume().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res.success) {
          this.resumeData = res.data || null;
        } else {
          this.errorMessage = res.message || 'Impossible de charger la reprise du parcours.';
        }
      },
      error: err => {
        this.errorMessage = err.error?.message || 'Impossible de charger la reprise du parcours.';
      }
    });
  }

  onEnroll(pathId: number): void {
    this.loading = true;
    this.errorMessage = '';
    this.learningService.enrollPath(pathId).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.loading = false;
        if (res.success) {
          this.showToast('Inscription confirmée ! Ouverture du Cours #1...');
          this.learningService.getPaths().pipe(takeUntil(this.destroy$)).subscribe(pathsRes => {
            if (pathsRes.success && pathsRes.data) {
              this.paths = pathsRes.data;
              const p = this.paths.find(x => x.id === pathId);
              const targetCourseId = p?.courses?.[0]?.id;
              if (targetCourseId) this.openCourse(targetCourseId);
              else this.errorMessage = 'Ce parcours ne contient aucun cours disponible.';
            }
          });
        }
      },
      error: err => {
        this.loading = false;
        const msg = err.error?.message || '';
        if (msg.includes('deja inscrit') || msg.includes('déjà inscrit')) {
          this.showToast('Vous êtes déjà inscrit. Ouvrez un cours depuis le parcours.');
        } else {
          this.errorMessage = msg || 'Impossible de s\'inscrire au parcours.';
        }
      }
    });
  }

  onResumeAction(): void {
    if (!this.resumeData) return;
    if (this.resumeData.activityType === 'LESSON' && this.resumeData.activityId) {
      if (this.resumeData.courseId) {
        this.learningService.getCourseDetail(this.resumeData.courseId).pipe(takeUntil(this.destroy$)).subscribe({
          next: res => {
            if (res.success && res.data) {
              this.selectedCourse = this.normalizeCourseDetail(res.data);
            }
          }
        });
      }
      this.openLesson(this.resumeData.activityId);
      return;
    }
    if (this.resumeData.activityType === 'QUIZ' && this.resumeData.activityId) {
      if (this.resumeData.courseId) {
        this.learningService.getCourseDetail(this.resumeData.courseId).pipe(takeUntil(this.destroy$)).subscribe({
          next: res => {
            if (res.success && res.data) {
              this.selectedCourse = this.normalizeCourseDetail(res.data);
            }
          }
        });
      }
      this.startQuiz(this.resumeData.activityId);
      return;
    }
    if (this.resumeData.activityType === 'SCENARIO' && this.resumeData.activityCode) {
      this.setTab('simulator');
      this.startScenario(this.resumeData.activityCode);
      return;
    }
    if (this.resumeData.courseId) {
      this.openCourse(this.resumeData.courseId);
    } else if (this.resumeData.pathId) {
      this.onEnroll(this.resumeData.pathId);
    } else if (this.paths.length) {
      this.onEnroll(this.paths[0].id);
    }
  }

  private normalizeCourseDetail(course: any): CourseDetail {
    return {
      ...course,
      isUnlocked: !!(course.unlocked ?? course.isUnlocked ?? true),
      isCompleted: !!(course.completed ?? course.isCompleted),
      lessons: (course.lessons || []).map((l: any) => ({
        ...l,
        isCompleted: !!(l.completed ?? l.isCompleted)
      }))
    };
  }

  // ==========================================
  // 2. ÉCRAN B : LISTE DES COURS & DÉBLOCAGE
  // ==========================================
  openDefaultCourseTab(): void {
    if (this.selectedCourse) {
      this.activeTab = 'course';
      this.errorMessage = '';
      return;
    }
    this.activeTab = 'course';
    this.errorMessage = '';
    if (this.coursesOfCurrentPath.length) {
      const firstAvail = this.coursesOfCurrentPath.find(c => c.isUnlocked) || this.coursesOfCurrentPath[0];
      this.openCourse(firstAvail.id);
      return;
    }
    for (const p of this.paths) {
      const pCourses = (p as any).courses as CourseSummary[] | undefined;
      if (pCourses && pCourses.length) {
        const avail = pCourses.find(c => c.status !== 'DRAFT' && c.status !== 'ARCHIVED') || pCourses[0];
        this.openCourse(avail.id);
        return;
      }
    }
    if (this.paths.length) {
      const firstPathId = this.paths[0].id;
      this.loading = true;
      this.learningService.getCoursesByPath(firstPathId).pipe(takeUntil(this.destroy$)).subscribe({
        next: cRes => {
          this.loading = false;
          if (cRes.success && cRes.data && cRes.data.length) {
            this.coursesOfCurrentPath = cRes.data.map((c: any) => ({
              ...c,
              isUnlocked: !!(c.unlocked ?? c.isUnlocked),
              isCompleted: !!(c.completed ?? c.isCompleted)
            }));
            const pick = this.coursesOfCurrentPath.find(c => c.isUnlocked) || this.coursesOfCurrentPath[0];
            this.openCourse(pick.id);
          } else {
            this.errorMessage = 'Aucun cours publié disponible pour le moment.';
          }
        },
        error: () => {
          this.loading = false;
          this.errorMessage = 'Impossible de charger les cours disponibles.';
        }
      });
      return;
    }
    this.openCourse(this.resumeData?.courseId || 1);
  }

  openCourse(courseId: number): void {
    this.loading = true;
    this.errorMessage = '';
    this.learningService.getCourseDetail(courseId).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.loading = false;
        if (res.success && res.data) {
          this.selectedCourse = this.normalizeCourseDetail(res.data);
          this.activeTab = 'course';
          const pId = this.selectedCourse.pathId || 1;
          this.learningService.enrollPath(pId).subscribe({ next: () => {}, error: () => {} });
          this.learningService.getCoursesByPath(pId).subscribe({
            next: cRes => {
              if (cRes.success && cRes.data) {
                this.coursesOfCurrentPath = cRes.data.map((c: any) => ({
                  ...c,
                  isUnlocked: !!(c.unlocked ?? c.isUnlocked),
                  isCompleted: !!(c.completed ?? c.isCompleted)
                }));
              }
            }
          });
        }
      },
      error: err => {
        this.loading = false;
        this.errorMessage = err.error?.message || 'Impossible d\'ouvrir le cours.';
      }
    });
  }

  // ==========================================
  // 3. ÉCRAN C : LECTEUR DE LEÇON
  // ==========================================
  openLesson(lessonId: number): void {
    this.loading = true;
    this.learningService.getLessonDetail(lessonId).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.loading = false;
        if (res.success && res.data) {
          const d: any = res.data;
          this.selectedLesson = {
            ...d,
            isCompleted: !!(d.completed ?? d.isCompleted)
          };
          this.activeTab = 'lesson';
          this.lessonViewMode = 'practice';
          this.lessonCoachMessage = `Bonjour Trader. Nous étudions "${this.selectedLesson?.title || 'cette notion'}". Observez la situation de mission, répondez au défi interactif ou demandez-moi un indice à tout moment.`;
          const pId = this.selectedLesson!.pathId || (this.selectedCourse && this.selectedCourse.pathId) || 1;
          this.learningService.enrollPath(pId).subscribe({ next: () => {}, error: () => {} });
        }
      },
      error: err => {
        this.loading = false;
        this.errorMessage = err.error?.message || 'Impossible de charger la leçon.';
      }
    });
  }

  onCompleteLesson(lessonId: number): void {
    this.completingLesson = true;
    this.errorMessage = '';
    const pId = (this.selectedLesson && this.selectedLesson.pathId) || (this.selectedCourse && this.selectedCourse.pathId) || 1;

    const doComplete = () => {
      this.learningService.completeLesson(lessonId).pipe(takeUntil(this.destroy$)).subscribe({
        next: res => {
          this.completingLesson = false;
          if (res.success) {
            if (this.selectedLesson) this.selectedLesson.isCompleted = true;
            this.showToast('Leçon validée avec succès ! +50 XP accordés.');
            if (this.selectedCourse) {
              this.openCourse(this.selectedCourse.id);
            }
          }
        },
        error: err => {
          this.completingLesson = false;
          this.errorMessage = err.error?.message || 'Erreur lors de la validation.';
        }
      });
    };

    // Ensure enrolled first, then complete
    this.learningService.enrollPath(pId).subscribe({
      next: () => doComplete(),
      error: () => doComplete()
    });
  }

  goToCourseQuiz(): void {
    const courseId = this.selectedLesson?.courseId || this.selectedCourse?.id;
    if (!courseId) {
      this.errorMessage = 'Aucun module sélectionné pour démarrer le quiz.';
      return;
    }

    this.loading = true;
    this.errorMessage = '';

    this.learningService.getCourseDetail(courseId).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.loading = false;
        if (!res.success || !res.data) {
          this.errorMessage = res.message || 'Impossible de charger le module.';
          return;
        }

        this.selectedCourse = this.normalizeCourseDetail(res.data);
        const quizId = this.selectedCourse.quizId || this.selectedCourse.quiz?.id;
        if (!quizId) {
          this.errorMessage = 'Aucun quiz de validation n’est configuré pour ce module.';
          return;
        }

        this.startQuiz(quizId);
      },
      error: err => {
        this.loading = false;
        this.errorMessage = err.error?.message || 'Impossible de charger le quiz du module.';
      }
    });
  }

  // ==========================================
  // 4. ÉCRAN D : QUIZ CHRONOMÉTRÉ ANTI-TRICHE
  // ==========================================
  startQuiz(quizId: number): void {
    this.loading = true;
    this.errorMessage = '';
    this.userQuizAnswers = {};
    this.quizResult = null;
    this.attemptResultError = '';
    sessionStorage.removeItem(this.LAST_ATTEMPT_KEY);

    this.learningService.startQuiz(quizId).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.loading = false;
        if (res.success && res.data) {
          this.quizSession = res.data;
          this.activeTab = 'quiz';
          this.router.navigate([], {
            relativeTo: this.route,
            queryParams: { tab: 'quiz', attemptId: null },
            queryParamsHandling: 'merge',
            replaceUrl: true
          });

          // Calcul timer serveur basé sur expiresAt
          const expires = new Date(this.quizSession.expiresAt).getTime();
          const now = new Date().getTime();
          this.quizTimeRemaining = Math.max(0, Math.floor((expires - now) / 1000));
          this.updateQuizTimeDisplay();
          window.scrollTo({ top: 0, behavior: 'smooth' });
        }
      },
      error: err => {
        this.loading = false;
        const msg = err.error?.message || '';
        this.errorMessage = msg || 'Impossible de démarrer le quiz.';
        window.scrollTo({ top: 0, behavior: 'smooth' });
      }
    });
  }

  updateQuizTimeDisplay(): void {
    const m = Math.floor(this.quizTimeRemaining / 60);
    const s = this.quizTimeRemaining % 60;
    this.quizTimeDisplay = `${m < 10 ? '0' : ''}${m}:${s < 10 ? '0' : ''}${s}`;
  }

  selectQuizOption(questionId: number, option: string): void {
    this.userQuizAnswers[questionId] = option;
  }

  submitQuiz(isAuto = false): void {
    if (!this.quizSession || this.quizSubmitting) return;

    const questionsList = this.quizSession.questions || [];
    const answeredCount = questionsList.filter(q => !!this.userQuizAnswers[q.id]).length;
    if (!isAuto && answeredCount < questionsList.length) {
      this.errorMessage = `Veuillez répondre à toutes les questions avant de soumettre (${answeredCount}/${questionsList.length} répondues).`;
      this.showToast(this.errorMessage);
      return;
    }

    const mapOptionToBackendEnum = (opt: string | undefined): 'A' | 'B' | 'C' | 'D' | null => {
      if (!opt) return null;
      const clean = opt.replace('OPTION_', '').trim().toUpperCase();
      if (clean === 'A' || clean === 'B' || clean === 'C' || clean === 'D') {
        return clean;
      }
      return null;
    };

    const answersPayload: SubmitQuizAnswer[] = questionsList.map(q => ({
      questionId: q.id,
      selectedOption: mapOptionToBackendEnum(this.userQuizAnswers[q.id])
    }));

    this.quizSubmitting = true;
    this.errorMessage = '';
    this.learningService.submitQuiz(this.quizSession.attemptId, answersPayload).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.quizSubmitting = false;
        if (res.success && res.data) {
          const normalizedResult = this.normalizeQuizResult(res.data);
          this.quizResult = normalizedResult;
          this.quizSession = null;
          this.selectedAttemptResult = normalizedResult;
          if (normalizedResult.attemptId) {
            sessionStorage.setItem(this.LAST_ATTEMPT_KEY, String(normalizedResult.attemptId));
            // Redirection directe vers l'onglet Mes Erreurs (tab=mistakes) dès la fin du quiz
            this.setTab('mistakes', false);
            this.router.navigate([], {
              relativeTo: this.route,
              queryParams: { tab: 'mistakes', attemptId: normalizedResult.attemptId },
              queryParamsHandling: 'merge',
              replaceUrl: true
            });
          } else {
            this.setTab('mistakes', false);
          }

          if (normalizedResult.passed) {
            this.showToast(`Félicitations ! Quiz validé avec ${normalizedResult.score}% (+${normalizedResult.xpEarned} XP)`);
            if (this.selectedCourse) {
              this.openCourse(this.selectedCourse.id);
            }
          } else {
            this.showToast(`Quiz complété : Score ${normalizedResult.score}%. Consultez vos erreurs ci-dessous.`);
          }
          this.loadUserProgressAndBadges();
          this.loadQuizHistory();
          this.loadMistakes();
        }
      },
      error: err => {
        this.quizSubmitting = false;
        this.errorMessage = err.error?.message || 'Erreur lors de la soumission du quiz.';
      }
    });
  }

  private normalizeQuizResult(data: any): QuizResultResponse {
    return {
      ...data,
      corrections: (data?.corrections || []).map((c: any) => ({
        ...c,
        isCorrect: !!(c.correct ?? c.isCorrect)
      }))
    };
  }

  getOptionLabel(
    item: { optionA?: string; optionB?: string; optionC?: string; optionD?: string } | null | undefined,
    choice: string | null | undefined
  ): string {
    if (!choice) {
      return 'Non répondu';
    }
    const clean = choice.replace('OPTION_', '').trim().toUpperCase();
    const map: Record<string, string | undefined> = {
      A: item?.optionA,
      B: item?.optionB,
      C: item?.optionC,
      D: item?.optionD
    };
    const labelText = map[clean];
    return labelText ? `${clean} — ${labelText}` : clean;
  }

  viewQuizAttemptResult(attemptId: number, showInMistakesDetail = true, syncUrl = true): void {
    if (!attemptId) return;
    this.attemptResultLoading = true;
    this.attemptResultError = '';

    this.learningService.getQuizAttemptResult(attemptId).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.attemptResultLoading = false;
        if (res.success && res.data) {
          const normalized = this.normalizeQuizResult(res.data);
          sessionStorage.setItem(this.LAST_ATTEMPT_KEY, String(normalized.attemptId));

          if (showInMistakesDetail) {
            this.selectedAttemptResult = normalized;
            this.activeTab = 'mistakes';
          } else {
            this.quizResult = normalized;
            this.quizSession = null;
            this.selectedAttemptResult = normalized;
            this.activeTab = 'quiz';
          }

          if (syncUrl) {
            this.router.navigate([], {
              relativeTo: this.route,
              queryParams: {
                tab: showInMistakesDetail ? 'mistakes' : 'quiz',
                attemptId: normalized.attemptId
              },
              queryParamsHandling: 'merge',
              replaceUrl: true
            });
          }
          window.scrollTo({ top: 0, behavior: 'smooth' });
        } else {
          this.attemptResultError = res?.message || 'Résultat de tentative indisponible.';
        }
      },
      error: err => {
        this.attemptResultLoading = false;
        if (err?.status === 404) {
          this.attemptResultError = `Tentative #${attemptId} introuvable.`;
          sessionStorage.removeItem(this.LAST_ATTEMPT_KEY);
        } else if (err?.status === 403) {
          this.attemptResultError = 'Accès refusé : vous ne pouvez consulter que vos propres tentatives de quiz.';
        } else if (err?.status === 0) {
          this.attemptResultError = 'Serveur inaccessible. Impossible de charger les corrections.';
        } else {
          this.attemptResultError = err?.error?.message || 'Impossible de récupérer les corrections de cette tentative.';
        }
      }
    });
  }

  closeAttemptDetail(): void {
    this.selectedAttemptResult = null;
    this.attemptResultError = '';
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { tab: 'mistakes', attemptId: null },
      queryParamsHandling: 'merge',
      replaceUrl: true
    });
  }

  // ==========================================
  // 5. ÉCRAN E : CAHIER D'ERREURS (MISTAKES)
  // ==========================================
  loadMistakes(): void {
    this.mistakesLoading = true;
    this.mistakesError = '';
    this.learningService.getMistakes().pipe(takeUntil(this.destroy$)).subscribe({
      next: (res: any) => {
        this.mistakesLoading = false;
        if (res && res.success && res.data) {
          if (Array.isArray(res.data)) {
            this.mistakesList = res.data;
          } else if (res.data.content && Array.isArray(res.data.content)) {
            this.mistakesList = res.data.content;
          } else if (res.data.mistakes && Array.isArray(res.data.mistakes)) {
            this.mistakesList = res.data.mistakes;
          } else {
            this.mistakesList = [];
          }
        } else {
          this.mistakesList = [];
        }
      },
      error: err => {
        this.mistakesLoading = false;
        this.mistakesList = [];
        this.mistakesError = err?.status === 0
          ? 'Serveur inaccessible lors du chargement du cahier d’erreurs.'
          : (err?.error?.message || 'Impossible de charger vos erreurs.');
      }
    });
  }

  // ==========================================
  // 6. ÉCRAN F : SIMULATEUR SALLE DE MARCHÉ
  // ==========================================
  loadSimulatorScenarios(): void {
    this.scenarioLoading = true;
    this.learningService.getScenarios().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.scenarioLoading = false;
        if (res.success && res.data) {
          this.scenariosList = res.data;
        }
      },
      error: err => {
        this.scenarioLoading = false;
        this.errorMessage = err.error?.message || 'Impossible de charger les scénarios.';
      }
    });
  }

  startScenario(code: string): void {
    this.currentActiveScenarioCode = code;
    this.scenarioLoading = true;
    this.errorMessage = '';
    this.scenarioCompletion = null;
    this.selectedChoiceId = null;
    this.lastDecisionFeedback = null;
    this.activeTab = 'simulator';

    this.learningService.startScenario(code).pipe(takeUntil(this.destroy$)).subscribe({
      next: (res: any) => {
        if (!res.success || !res.data) {
          this.scenarioLoading = false;
          this.errorMessage = res.message || 'Impossible de démarrer la session.';
          return;
        }

        const sid = res.data.id ?? res.data.sessionId;
        if (!sid) {
          this.scenarioLoading = false;
          this.errorMessage = 'Le serveur n’a pas renvoyé l’identifiant de session.';
          return;
        }
        this.currentScenarioSessionId = sid;
        if (res.data.currentBalance != null || res.data.initialBalance != null) {
          this.currentScenarioBalance = res.data.currentBalance ?? res.data.initialBalance ?? 0;
        }
        this.loadScenarioStep(sid);
      },
      error: err => {
        this.scenarioLoading = false;
        const msg = err.error?.message || '';
        const match = msg.match(/ID #(\d+)/);
        if (match && match[1]) {
          const activeSid = Number(match[1]);
          this.currentScenarioSessionId = activeSid;
          this.showToast(`Reprise de la session en cours #${activeSid}...`);
          this.loadScenarioStep(activeSid);
        } else {
          this.errorMessage = msg || 'Impossible de démarrer la session.';
        }
      }
    });
  }

  loadScenarioStep(sessionId: number): void {
    this.scenarioLoading = true;
    this.selectedChoiceId = null;
    this.learningService.getCurrentStep(sessionId).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.scenarioLoading = false;
        if (res.success && res.data) {
          this.currentScenarioStep = res.data;
          this.activeTab = 'simulator';
          this.generateOrderBook(this.currentScenarioStep.currentPrice, this.currentScenarioStep.primaryAsset);
        } else {
          this.currentScenarioStep = null;
          this.errorMessage = res.message || 'Le serveur n’a pas renvoyé l’étape de la session.';
        }
      },
      error: err => {
        this.scenarioLoading = false;
        const msg = err.error?.message || '';
        if (msg.includes('POST /finish') || msg.includes('finaliser la session')) {
          this.completeScenario();
        } else {
          this.errorMessage = msg || 'Erreur lors du chargement de l\'étape.';
        }
      }
    });
  }

  selectChoice(c: any): void {
    this.selectedChoiceId = c?.choiceId || c?.id || null;
  }

  submitScenarioDecision(): void {
    if (!this.currentScenarioSessionId || !this.selectedChoiceId || this.scenarioSubmitting) return;

    this.scenarioSubmitting = true;
    this.errorMessage = '';
    this.learningService.submitDecision(this.currentScenarioSessionId, this.selectedChoiceId).pipe(takeUntil(this.destroy$)).subscribe({
      next: (res: any) => {
        this.scenarioSubmitting = false;
        if (res.success && res.data) {
          const choice = this.currentScenarioStep?.choices?.find(c => (c.choiceId || c.id) === this.selectedChoiceId);
          const actionText = choice?.action || choice?.label || '';
          const choiceLabel = choice?.label || actionText;
          this.lastDecisionFeedback = { ...res.data, chosenLabel: choiceLabel };
          this.consumeOrderBookLiquidity(actionText, res.data.executedPrice || this.currentScenarioStep?.currentPrice);
          this.debriefScenarioDecision(res.data);
          this.reactToLearnerDecision(choiceLabel, res.data);
          if (res.data.currentBalance != null) {
            this.currentScenarioBalance = res.data.currentBalance;
          }
          const isLast = !!(res.data.lastStep ?? res.data.isLastStep ?? res.data.liquidated);
          if (isLast) {
            this.showToast(res.data.liquidated
              ? 'Compte liquidé (>80% de perte). Clôture et débriefing en cours...'
              : 'Dernière étape validée ! Calcul du bilan final...');
            this.completeScenario();
          } else {
            const pnlStr = res.data.resultPnl != null ? ` (PnL: ${res.data.resultPnl >= 0 ? '+' : ''}${res.data.resultPnl} EUR)` : '';
            this.showToast(`Ordre exécuté à ${res.data.executedPrice || ''}${pnlStr} • ${res.data.feedbackMessage || 'Étape franchie'}`);
            this.loadScenarioStep(this.currentScenarioSessionId!);
          }
        }
      },
      error: err => {
        this.scenarioSubmitting = false;
        this.errorMessage = err.error?.message || 'Erreur lors de la transmission de l\'ordre.';
      }
    });
  }

  // =============================================
  // CARNET D'ORDRES LEVEL 2 (ORDER BOOK / DOM) — Méthodes
  // =============================================
  toggleOrderBook(): void {
    this.showOrderBook = !this.showOrderBook;
  }

  getOrderBookPrecision(): number {
    const asset = this.currentScenarioStep?.primaryAsset || '';
    const price = this.currentScenarioStep?.currentPrice || 1;
    if (asset.includes('USD') || asset.includes('EUR') || asset.includes('GBP') || price < 5) return 4;
    if (price > 1000) return 0;
    return 2;
  }

  generateOrderBook(price: number, asset: string): void {
    if (!price || price <= 0) return;

    const isForex = asset.includes('USD') || asset.includes('EUR') || asset.includes('GBP') || price < 5;
    const isCrypto = price > 1000;
    const precision = isForex ? 4 : (isCrypto ? 0 : 2);
    const tick = isForex ? 0.0001 : (isCrypto ? 15 : 0.25);
    const spread = isForex ? 0.0002 : (isCrypto ? 25 : 0.5);
    const spreadPips = isForex ? 2.0 : Number(spread.toFixed(1));

    const halfSpread = spread / 2;
    const bestAskPrice = Number((price + halfSpread).toFixed(precision));
    const bestBidPrice = Number((price - halfSpread).toFixed(precision));

    const baseLotSize = isForex ? 14000 : (isCrypto ? 0.8 : 280);

    // 5 Asks (Ventes : du prix le plus haut jusqu'au best ask)
    const rawAsks: OrderBookLevel[] = [];
    for (let i = 4; i >= 0; i--) {
      const askP = Number((bestAskPrice + (i * tick)).toFixed(precision));
      const mult = 1 + (((Math.sin(price * 11 + i * 3) + 1) / 2) * 2.2);
      const size = Math.round(baseLotSize * mult);
      rawAsks.push({
        price: askP,
        size,
        total: 0,
        depthPercent: 0,
        executedFlash: false
      });
    }

    // Calcul cumulatif et profondeurs Asks
    let runningAskTotal = 0;
    for (let i = rawAsks.length - 1; i >= 0; i--) {
      runningAskTotal += rawAsks[i].size;
      rawAsks[i].total = runningAskTotal;
    }
    const maxAskTotal = runningAskTotal || 1;
    for (const ask of rawAsks) {
      ask.depthPercent = Math.min(100, Math.round((ask.total / maxAskTotal) * 100));
    }

    // 5 Bids (Achats : du best bid jusqu'au plus bas)
    const rawBids: OrderBookLevel[] = [];
    let runningBidTotal = 0;
    for (let i = 0; i < 5; i++) {
      const bidP = Number((bestBidPrice - (i * tick)).toFixed(precision));
      const mult = 1 + (((Math.cos(price * 13 + i * 4) + 1) / 2) * 2.4);
      const size = Math.round(baseLotSize * mult);
      runningBidTotal += size;
      rawBids.push({
        price: bidP,
        size,
        total: runningBidTotal,
        depthPercent: 0,
        executedFlash: false
      });
    }
    const maxBidTotal = runningBidTotal || 1;
    for (const bid of rawBids) {
      bid.depthPercent = Math.min(100, Math.round((bid.total / maxBidTotal) * 100));
    }

    const totalBidVol = runningBidTotal;
    const totalAskVol = runningAskTotal;
    const grandTotal = totalBidVol + totalAskVol || 1;
    const bidPressure = Math.round((totalBidVol / grandTotal) * 100);
    const askPressure = 100 - bidPressure;

    this.orderBook = {
      asset,
      spread,
      spreadPips,
      midPrice: price,
      asks: rawAsks,
      bids: rawBids,
      totalBidVolume: totalBidVol,
      totalAskVolume: totalAskVol,
      bidPressurePercent: bidPressure,
      askPressurePercent: askPressure
    };
  }

  consumeOrderBookLiquidity(action: string, executedPrice?: number): void {
    if (!this.orderBook) return;

    if (this.orderBookFlashTimer) {
      clearTimeout(this.orderBookFlashTimer);
    }

    const upper = (action || '').toUpperCase();
    if (upper.includes('ACHAT') || upper.includes('BUY') || upper.includes('LONG')) {
      this.lastOrderBookAction = 'BUY';
      const bestAsk = this.orderBook.asks[this.orderBook.asks.length - 1];
      if (bestAsk) {
        bestAsk.executedFlash = true;
        bestAsk.size = Math.max(500, Math.round(bestAsk.size * 0.4));
      }
      this.orderBookExecutionToast = `Ordre Achat exécuté @ ${executedPrice || bestAsk?.price} • Liquidité absorbée au Best Ask`;
    } else if (upper.includes('VENTE') || upper.includes('SELL') || upper.includes('SHORT')) {
      this.lastOrderBookAction = 'SELL';
      const bestBid = this.orderBook.bids[0];
      if (bestBid) {
        bestBid.executedFlash = true;
        bestBid.size = Math.max(500, Math.round(bestBid.size * 0.4));
      }
      this.orderBookExecutionToast = `Ordre Vente exécuté @ ${executedPrice || bestBid?.price} • Liquidité absorbée au Best Bid`;
    } else {
      this.lastOrderBookAction = 'WAIT';
      this.orderBookExecutionToast = 'Position neutre • Carnet stable';
    }

    this.orderBookFlashTimer = setTimeout(() => {
      if (this.orderBook) {
        for (const a of this.orderBook.asks) a.executedFlash = false;
        for (const b of this.orderBook.bids) b.executedFlash = false;
      }
      this.orderBookExecutionToast = '';
      this.lastOrderBookAction = null;
    }, 2800);
  }

  debriefScenarioDecision(data: any): void {
    if (!data) return;

    const pnl = data.resultPnl != null ? Number(data.resultPnl) : 0;
    const isWin = pnl >= 0;
    const pnlFormatted = `${isWin ? '+' : ''}${Math.round(pnl)} EUR`;
    const feedback = data.feedbackMessage || (isWin ? 'Décision technique conforme aux règles de marché.' : 'Décision à risque élevé.');

    this.stopCoachVoice();
    this.coachExplanationTitle = isWin ? `Décision Gagnante (${pnlFormatted})` : `Décision Risquée (${pnlFormatted})`;

    let spoken: string;
    let display: string;

    if (isWin) {
      spoken = `Bravo Trader ! Ordre bien exécuté. ${feedback} Votre position enregistre un gain de ${Math.round(pnl)} euros. Vous avez respecté la discipline.`;
      display = `Débriefing du Coach — Décision maîtrisée :\n\n• Résultat financier : ${pnlFormatted}\n• Analyse technique : ${feedback}\n• Règle validée : Positionnement optimal et préservation du capital.`;
    } else {
      spoken = `Attention Trader ! ${feedback} Cette décision engendre une perte de ${Math.abs(Math.round(pnl))} euros. Observez l'invalidation sur le graphique.`;
      display = `Débriefing du Coach — Point d'amélioration :\n\n• Résultat financier : ${pnlFormatted}\n• Écart identifié : ${feedback}\n• Conseil du Mentor : Attendez une confirmation claire et protégez toujours votre position par un Stop-Loss adapté.`;
    }

    this.coachExplanationText = display;
    this.coachPlayingVoice = true;
    this.voiceCopilotService.speak(spoken, () => {
      this.coachPlayingVoice = false;
    });

    // Highlight visuel sur le cours
    this.activeCoachHighlight = isWin ? 'CURRENT_PRICE' : 'RESISTANCE';
    setTimeout(() => {
      this.activeCoachHighlight = null;
    }, 4500);
  }

  completeScenario(): void {
    if (!this.currentScenarioSessionId) return;
    this.scenarioLoading = true;
    this.learningService.completeScenario(this.currentScenarioSessionId).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.scenarioLoading = false;
        if (res.success && res.data) {
          this.scenarioCompletion = res.data;
          this.currentScenarioStep = null;
          this.currentScenarioSessionId = null;
          this.lastDecisionFeedback = null;
          this.showToast(`Session clôturée : Score ${res.data.finalScore}/100 (+${res.data.xpEarned} XP)`);
          const finalSpoken = `Séance de trading terminée ! Vous obtenez un score final de ${res.data.finalScore} sur 100 avec un gain de ${res.data.xpEarned} points d'expérience. ${res.data.passed ? 'Félicitations pour votre rigueur et votre discipline de marché !' : 'Poursuivez votre entraînement sur la gestion du risque et le Stop-Loss.'}`;
          this.voiceCopilotService.speak(finalSpoken);
          this.loadSimulationHistory();
          this.loadUserProgressAndBadges();
          if (this.activeChallengeContext) {
            this.loadChallengesTab();
          }
        }
      },
      error: err => {
        this.scenarioLoading = false;
        this.errorMessage = err.error?.message || 'Erreur lors de la clôture de la session.';
      }
    });
  }

  get soloPostMissionCoachAdvice(): {
    headline: string;
    reason: string;
    actionType: 'SCENARIO' | 'EXERCISE';
    targetCode: string;
    actionLabel: string;
  } {
    const c = this.scenarioCompletion;
    if (!c) {
      return {
        headline: 'Continuez votre progression pratique',
        reason: 'Enchaînez avec un atelier ciblé pour ancrer vos réflexes.',
        actionType: 'SCENARIO',
        targetCode: 'EXERCISE_RISK_SIZING',
        actionLabel: 'Atelier Gestion du Risque →'
      };
    }
    const riskScore = c.riskManagementScore ?? 100;
    const discScore = c.disciplineScore ?? 100;
    if (c.liquidated || riskScore < 70) {
      return {
        headline: 'Axe prioritaire : dimensionnement & Stop-Loss',
        reason: 'Votre protection du capital peut être renforcée. Cet exercice pratique entraîne le réglage exact de la taille de position.',
        actionType: 'EXERCISE',
        targetCode: 'EXERCISE_RISK_SIZING',
        actionLabel: 'S\'entraîner sur Risk Sizing →'
      };
    }
    if (discScore < 70) {
      return {
        headline: 'Axe prioritaire : lecture du carnet & timing d\'entrée',
        reason: 'Attendre la confirmation de liquidité avant d\'entrer améliore nettement votre discipline.',
        actionType: 'EXERCISE',
        targetCode: 'EXERCISE_BREAKOUT_CONFIRMATION',
        actionLabel: 'Pratiquer Validation Breakout →'
      };
    }
    return {
      headline: 'Excellente maîtrise ! Passez au scénario dynamique suivant.',
      reason: 'Vos indicateurs de discipline et de risque sont solides. Testez votre réactivité face à une tendance multi-étapes.',
      actionType: 'SCENARIO',
      targetCode: 'SIMULATION_TREND_FOLLOWING',
      actionLabel: 'Lancer Suivi de Tendance →'
    };
  }

  launchSoloCoachAdvice(): void {
    const advice = this.soloPostMissionCoachAdvice;
    this.activeChallengeContext = null;
    if (advice.actionType === 'EXERCISE') {
      this.startExercise(advice.targetCode);
    } else {
      this.startScenario(advice.targetCode);
    }
  }

  abandonSoloCompletion(): void {
    this.scenarioCompletion = null;
    this.activeChallengeContext = null;
  }

  onCoopPracticeRequested(scenarioCode: string): void {
    this.showCoopMode = false;
    this.coopRoomState = null;
    this.coopDuelState = null;
    this.activeChallengeContext = null;
    this.setTab('simulator');
    this.startScenario(scenarioCode);
  }

  get isCoopMissionActive(): boolean {
    return this.activeTab === 'challenges' && this.showCoopMode && !!this.coopRoomState;
  }

  abandonScenario(): void {
    if (!this.currentScenarioSessionId) return;
    this.scenarioLoading = true;
    this.learningService.abandonScenario(this.currentScenarioSessionId).pipe(takeUntil(this.destroy$)).subscribe({
      next: () => {
        this.scenarioLoading = false;
        this.currentScenarioSessionId = null;
        this.currentScenarioStep = null;
        this.lastDecisionFeedback = null;
        this.showToast('Session abandonnée. Vous pouvez démarrer un nouvel exercice.');
        this.loadSimulationHistory();
      },
      error: () => {
        this.scenarioLoading = false;
        this.errorMessage = 'Impossible d’abandonner la session. Elle est conservée pour que vous puissiez réessayer.';
      }
    });
  }

  loadSimulatorExercises(): void {
    this.learningService.getExercises().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res.success && res.data) {
          this.exercisesList = res.data;
        }
      },
      error: () => {}
    });
  }

  loadSimulationHistory(): void {
    this.learningService.getSimulationHistory().pipe(takeUntil(this.destroy$)).subscribe({
      next: (res: any) => {
        if (res && res.success && res.data) {
          this.simulationHistory = res.data.content || (Array.isArray(res.data) ? res.data : []);
        }
      },
      error: () => {}
    });
  }

  startExercise(id: string): void {
    this.currentActiveScenarioCode = id;
    this.activeChallengeContext = null;
    this.scenarioLoading = true;
    this.errorMessage = '';
    this.scenarioCompletion = null;
    this.selectedChoiceId = null;
    this.lastDecisionFeedback = null;
    this.activeTab = 'simulator';

    this.learningService.startExercise(id).pipe(takeUntil(this.destroy$)).subscribe({
      next: (res: any) => {
        if (!res.success || !res.data) {
          this.scenarioLoading = false;
          this.errorMessage = res.message || 'Impossible de démarrer l’exercice.';
          return;
        }

        const sid = res.data.id ?? res.data.sessionId;
        if (!sid) {
          this.scenarioLoading = false;
          this.errorMessage = 'Le serveur n’a pas renvoyé l’identifiant de session.';
          return;
        }
        this.currentScenarioSessionId = sid;
        if (res.data.currentBalance != null || res.data.initialBalance != null) {
          this.currentScenarioBalance = res.data.currentBalance ?? res.data.initialBalance ?? 0;
        }
        this.loadScenarioStep(sid);
      },
      error: err => {
        this.scenarioLoading = false;
        const msg = err.error?.message || '';
        const match = msg.match(/ID #(\d+)/);
        if (match && match[1]) {
          const activeSid = Number(match[1]);
          this.currentScenarioSessionId = activeSid;
          this.showToast(`Reprise de l'exercice en cours #${activeSid}...`);
          this.loadScenarioStep(activeSid);
        } else {
          this.errorMessage = msg || 'Impossible de démarrer l\'exercice.';
        }
      }
    });
  }

  // ==========================================
  // DÉFIS & COMPÉTITIONS (CHALLENGES)
  // ==========================================
  get filteredChallenges(): WeeklyChallenge[] {
    if (this.challengeCategoryFilter === 'ALL') return this.challengesList;
    return this.challengesList.filter(c => (c.category || 'WEEKLY') === this.challengeCategoryFilter);
  }

  getMyChallengeStatus(code: string): UserChallengeStatus | undefined {
    return this.myChallengesList.find(m => m.challengeCode === code);
  }

  loadChallengesTab(): void {
    this.loading = true;
    this.learningService.getChallenges().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res.success && res.data) {
          this.challengesList = res.data;
        }
      },
      error: () => {}
    });

    this.learningService.getMyChallenges().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.loading = false;
        if (res.success && res.data) {
          this.myChallengesList = res.data;
        }
      },
      error: () => {
        this.loading = false;
      }
    });

    this.learningService.getChallengeSummary().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res.success && res.data) {
          this.challengeSummary = res.data;
        }
      },
      error: () => {}
    });
  }

  openChallengeLeaderboard(challenge: WeeklyChallenge): void {
    this.selectedChallenge = challenge;
    this.challengeLeaderboardLoading = true;
    this.challengeLeaderboard = [];

    this.learningService.getChallengeLeaderboard(challenge.code).pipe(takeUntil(this.destroy$)).subscribe({
      next: (res: any) => {
        this.challengeLeaderboardLoading = false;
        if (res && res.success && res.data) {
          const rows = res.data.content || (Array.isArray(res.data) ? res.data : []);
          this.challengeLeaderboard = rows.map((r: any) => ({
            ...r,
            isCurrentUser: !!(r.currentUser ?? r.isCurrentUser)
          }));
        }
      },
      error: () => {
        this.challengeLeaderboardLoading = false;
      }
    });
  }

  openChallengeDuel(challenge: WeeklyChallenge): void {
    this.duelLoading = true;
    this.selectedDuel = null;
    this.learningService.getChallengeDuel(challenge.code).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.duelLoading = false;
        if (res.success && res.data) {
          this.selectedDuel = res.data;
        }
      },
      error: err => {
        this.duelLoading = false;
        this.showToast(err?.error?.message || 'Duel indisponible pour le moment.');
      }
    });
  }

  openChallengeDetail(challenge: WeeklyChallenge): void {
    this.selectedChallengeDetail = challenge;
  }

  closeChallengeDetail(): void {
    this.selectedChallengeDetail = null;
  }

  getChallengeCategoryLabel(category?: string): string {
    switch (category) {
      case 'DAILY': return 'Défi Quotidien';
      case 'WEEKLY': return 'Mission Hebdo';
      case 'DUEL': return 'Comparer mon score';
      case 'THEMATIC': return 'Thématique';
      default: return 'Compétition';
    }
  }

  getChallengeScenarioTitle(code?: string): string {
    if (!code) return 'Scénario Salle de Marché';
    const found = this.scenariosList.find(s => s.code === code) || this.exercisesList.find(e => e.code === code);
    return found?.title || code.replace(/_/g, ' ');
  }

  playChallenge(challenge: WeeklyChallenge): void {
    this.selectedChallengeDetail = null;
    this.activeChallengeContext = challenge;
    this.showToast(`Défi classé : ${challenge.title} (+${challenge.completionBonusXp || challenge.firstPlaceBonusXp} XP en jeu)`);
    this.setTab('simulator');
    this.startScenario(challenge.targetScenarioCode);
  }

  practiceChallengeInTeam(challenge: WeeklyChallenge, mode: RoomMode): void {
    this.selectedChallengeDetail = null;
    this.activeChallengeContext = null;
    this.showToast(
      mode === 'SQUAD'
        ? `Entraînement libre Escouade 4J sur « ${this.getChallengeScenarioTitle(challenge.targetScenarioCode)} » (hors classement Solo).`
        : `Entraînement libre Duo 2J sur « ${this.getChallengeScenarioTitle(challenge.targetScenarioCode)} » (hors classement Solo).`
    );
    this.enterCoopMode(mode, challenge.targetScenarioCode);
  }

  loadLeaderboardOnly(): void {
    this.learningService.getLeaderboard().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res.success && res.data) {
          this.leaderboardList = res.data;
        }
      },
      error: () => {}
    });
  }

  formatRemainingTime(seconds?: number): string {
    if (!seconds || seconds <= 0) return 'Clôturé';
    const d = Math.floor(seconds / 86400);
    const h = Math.floor((seconds % 86400) / 3600);
    const m = Math.floor((seconds % 3600) / 60);
    if (d > 0) return `${d}j ${h}h`;
    if (h > 0) return `${h}h ${m}m`;
    return `${m}m`;
  }

  getBadgeLabel(code: string): { iconType: string; title: string; desc: string; category: string } {
    const map: Record<string, { iconType: string; title: string; desc: string; category: string }> = {
      // Énumération standard BadgeType
      FIRST_COURSE_COMPLETED: { iconType: 'course', title: 'Premier Cours Validé', desc: 'Validation avec succès du premier cours théorique', category: 'achievement' },
      PERFECT_QUIZ: { iconType: 'quiz', title: 'Score Parfait Quiz', desc: 'Excellence académique : 100% de réussite à une évaluation', category: 'achievement' },
      DISCIPLINED_TRADER: { iconType: 'target', title: 'Trader Discipliné', desc: 'Respect strict du plan de trading et des règles d\'exécution', category: 'skill' },
      PORTFOLIO_MASTER: { iconType: 'portfolio', title: 'Gestionnaire Portefeuille', desc: 'Maîtrise de la diversification et de l\'allocation d\'actifs', category: 'skill' },
      RISK_GUARDIAN: { iconType: 'shield', title: 'Gardien du Risque', desc: 'Protection stricte du capital et Stop-Loss systématique', category: 'risk' },
      PATH_GRADUATE: { iconType: 'graduate', title: 'Diplômé du Cursus', desc: 'Validation officielle de l\'ensemble d\'un parcours académique', category: 'elite' },
      XP_CENTURION: { iconType: 'xp', title: 'Centurion XP', desc: 'Plafond des 100 points d\'expérience de marché franchi', category: 'achievement' },
      XP_MASTER: { iconType: 'xp', title: 'Maître de Séance XP', desc: 'Palier supérieur des 500 XP validé avec distinction', category: 'elite' },
      MARKET_DETECTIVE: { iconType: 'analyst', title: 'Analyste Chartist', desc: 'Détection précise des figures graphiques et cassures', category: 'skill' },
      VOLATILITY_SURVIVOR: { iconType: 'chart', title: 'Survie Volatilité', desc: 'Maintien de la position sans dépassement du drawdown max', category: 'risk' },
      DUEL_CHAMPION: { iconType: 'trophy', title: 'Champion de Défi', desc: 'Victoire en session compétitive sur le simulateur', category: 'elite' },
      CONSISTENT_IMPROVER: { iconType: 'chart', title: 'Progression Régulière', desc: 'Amélioration constante du ratio gains/pertes', category: 'skill' },
      STREAK_3_DAYS: { iconType: 'streak', title: 'Discipline 3 Jours', desc: '3 séances de marché consécutives complétées', category: 'achievement' },
      STREAK_7_DAYS: { iconType: 'streak', title: 'Discipline 7 Jours', desc: '7 séances de marché consécutives complétées', category: 'elite' },

      // Alias et défis
      FIRST_LESSON: { iconType: 'course', title: 'Première Leçon', desc: 'Première leçon pédagogique assimilée', category: 'achievement' },
      QUIZ_MASTER: { iconType: 'quiz', title: 'Maître des Quiz', desc: 'Excellence répétée sur les évaluations chronométrées', category: 'achievement' },
      MARKET_ANALYST: { iconType: 'analyst', title: 'Analyste de Marché', desc: 'Simulations multi-étapes franchies avec succès', category: 'skill' },
      PORTFOLIO_ARCHITECT: { iconType: 'portfolio', title: 'Architecte Portefeuille', desc: 'Calculs d\'allocation et R:R validés', category: 'skill' },
      CHALLENGE_STREAK_3: { iconType: 'streak', title: 'Série 3 Jours', desc: '3 défis consécutifs réussis', category: 'achievement' },
      CHALLENGE_STREAK_7: { iconType: 'streak', title: 'Série 7 Jours', desc: '7 défis consécutifs réussis', category: 'elite' },
      CHALLENGE_RISK_MASTER: { iconType: 'shield', title: 'Maître du Risque', desc: 'Défi complété avec ratio de risque exemplaire', category: 'risk' },
      CHALLENGE_DUEL_WINNER: { iconType: 'trophy', title: 'Vainqueur de Duel', desc: 'Victoire en duel 1v1 sur les marchés', category: 'elite' },
      CHALLENGE_ALL_ROUNDER: { iconType: 'trophy', title: 'Polyvalence Marché', desc: 'Participation active à plusieurs catégories de défis', category: 'elite' }
    };

    if (map[code]) return map[code];

    const cleanTitle = code
      .toLowerCase()
      .split('_')
      .map(w => w.charAt(0).toUpperCase() + w.slice(1))
      .join(' ');

    return { iconType: 'default', title: cleanTitle, desc: 'Accréditation officielle TradeX Academy', category: 'achievement' };
  }

  // --- SVG Radar Geometry Helpers ---
  getSkillRadarPolygonPoints(): string {
    if (!this.skillsList.length) return '';
    const n = this.skillsList.length;
    return this.skillsList.map((s, i) => {
      const pt = this.getSkillRadarCoord(i, n, Math.max(8, Math.min(100, s.mastery || 0)));
      return `${pt.x},${pt.y}`;
    }).join(' ');
  }

  getRadarGridPolygon(percent: number): string {
    const n = Math.max(3, this.skillsList.length || 6);
    return Array.from({ length: n }, (_, i) => {
      const pt = this.getSkillRadarCoord(i, n, percent);
      return `${pt.x},${pt.y}`;
    }).join(' ');
  }

  getSkillRadarCoord(index: number, total: number, percent: number): { x: number; y: number } {
    const cx = 140;
    const cy = 140;
    const maxR = 98;
    const angle = (Math.PI * 2 * index) / total - Math.PI / 2;
    const r = (percent / 100) * maxR;
    return {
      x: Math.round((cx + r * Math.cos(angle)) * 10) / 10,
      y: Math.round((cy + r * Math.sin(angle)) * 10) / 10
    };
  }

  hoveredRadarSkill: SkillMasteryItem | null = null;
  hoveredDcaPoint: { month: number; dcaVal: number; lumpVal: number; invested: number } | null = null;
  activeStrategyGlossary: string | null = null;

  getShortSkillLabel(s: SkillMasteryItem): string {
    const raw = (s.categoryLabel || s.category || '').trim();
    return raw.length > 16 ? raw.slice(0, 15) + '…' : raw;
  }

  getRadarLabelAnchor(index: number, total: number): string {
    const pt = this.getSkillRadarCoord(index, total, 122);
    if (pt.x < 126) return 'end';
    if (pt.x > 154) return 'start';
    return 'middle';
  }

  getStrategyTermExplanation(term: string | null): { title: string; text: string } | null {
    switch (term) {
      case 'DCA':
        return { title: 'DCA (Dollar Cost Averaging)', text: 'Investissement programmé à somme fixe chaque mois : achète plus d\'unités quand les prix baissent et lisse le coût d\'entrée.' };
      case 'LUMP':
        return { title: 'Achat Unique (Lump-Sum)', text: 'Engagement total du capital dès le premier mois : capte plus vite les marchés haussiers mais subit pleinement une correction précoce.' };
      case 'PRU':
        return { title: 'PRU (Prix de Revient Unitaire)', text: 'Coût d\'acquisition moyen pondéré de vos titres : en dessous de ce seuil, votre position cumulée est bénéficiaire.' };
      case 'DD':
        return { title: 'Drawdown Maximal', text: 'Baisse maximale mesurée entre un sommet historique du portefeuille et le creux suivant avant récupération.' };
      default:
        return null;
    }
  }

  // ==========================================
  // HISTORIQUE QUIZ & BADGES
  // ==========================================
  loadUserProgressAndBadges(): void {
    this.learningService.getMyProgress().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res.success && res.data) {
          this.userProgress = res.data;
        }
      },
      error: () => {}
    });

    this.learningService.getMyBadges().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res.success && res.data) {
          this.userBadges = res.data;
        }
      },
      error: () => {}
    });
  }

  loadQuizHistory(): void {
    this.historyLoading = true;
    this.historyError = '';
    this.learningService.getMyQuizHistory().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.historyLoading = false;
        if (res.success && res.data) {
          this.quizHistory = res.data;
        }
      },
      error: err => {
        this.historyLoading = false;
        this.historyError = err?.status === 0
          ? 'Serveur inaccessible lors du chargement de l’historique.'
          : (err?.error?.message || 'Impossible de charger votre historique de quiz.');
      }
    });
  }

  // ==========================================
  // VÉRIFICATION PUBLIQUE & IMPRESSION CERTIFICAT
  // ==========================================
  verifyCertificateCode(): void {
    const code = this.verifyCodeInput.trim();
    if (!code) {
      this.verificationMessage = 'Veuillez saisir un code de certificat.';
      return;
    }

    this.verifyingCertificate = true;
    this.verificationResult = null;
    this.verificationMessage = '';

    this.learningService.verifyCertificate(code).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.verifyingCertificate = false;
        if (res.success && res.data) {
          this.verificationResult = res.data;
          this.verificationMessage = res.data.valid ? 'Certificat authentique et validé par TradeX Academy !' : 'Certificat introuvable ou invalide.';
        } else {
          this.verificationMessage = 'Certificat introuvable.';
        }
      },
      error: err => {
        this.verifyingCertificate = false;
        this.verificationMessage = err.error?.message || 'Certificat non reconnu ou introuvable.';
      }
    });
  }

  printCertificate(): void {
    const pathId = this.selectedPath?.id || (this.paths && this.paths.length > 0 ? this.paths[0].id : 1);
    this.learningService.downloadCertificatePdf(pathId).subscribe({
      next: (blob: Blob) => {
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        const certCode = this.certificateData?.certificateCode ? `_${this.certificateData.certificateCode}` : '';
        a.download = `Certificat_TRADEX_PRO${certCode}.pdf`;
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        window.URL.revokeObjectURL(url);
      },
      error: () => {
        window.print();
      }
    });
  }

  // Impression de la fiche de cours
  
  getInteractiveTopicForLesson(): 'STOP_LOSS' | 'CANDLES' | 'ORDER_BOOK' {
    const t = ((this.selectedLesson?.title || '') + ' ' + (this.selectedLesson?.courseTitle || '')).toLowerCase();
    if (t.includes('stop') || t.includes('risque')) return 'STOP_LOSS';
    if (t.includes('bougie') || t.includes('chandelier') || t.includes('candle')) return 'CANDLES';
    return 'ORDER_BOOK';
  }

  onCoachPromptFromMission(prompt: string): void {
    this.lessonCoachMessage = prompt;
  }

  askLessonCoach(question: string): void {
    this.lessonCoachQuestion = question;
    this.submitLessonCoachQuestion();
  }

  submitLessonCoachQuestion(): void {
    const q = this.lessonCoachQuestion.trim();
    if (!q) return;
    this.lessonCoachQuestion = '';
    this.coachLoading = true;

    this.voiceCopilotService.askSimulatorCoach({
      action: 'ASK',
      asset: 'EUR/USD',
      currentPrice: 1.0880,
      stepIndex: this.selectedLesson?.position || 1,
      totalSteps: this.selectedCourse?.totalLessons || 3,
      situation: `Leçon : ${this.selectedLesson?.title || ''} (${this.selectedLesson?.courseTitle || ''})`,
      userQuestion: q
    }).subscribe({
      next: (resp: any) => {
        this.coachLoading = false;
        const msg = resp?.data?.display_text || resp?.data?.spoken_response || "Voici l'explication pédagogique pour cette notion.";
        this.lessonCoachMessage = msg;
        if (this.voiceIsSpeaking) {
          this.voiceCopilotService.stopSpeaking();
          this.voiceCopilotService.speak(msg);
        }
      },
      error: () => {
        this.coachLoading = false;
        this.lessonCoachMessage = 'Analysez attentivement le graphique et appliquez une gestion stricte du risque.';
      }
    });
  }

  toggleLessonCoachVoice(): void {
    if (this.voiceIsSpeaking) {
      this.voiceCopilotService.stopSpeaking();
      this.voiceIsSpeaking = false;
      return;
    }
    const txt = this.lessonCoachMessage || `Bienvenue sur la leçon ${this.selectedLesson?.title || ''}. Observez la mission et posez-moi vos questions.`;
    this.voiceIsSpeaking = true;
    this.voiceCopilotService.speak(txt, () => {
      this.voiceIsSpeaking = false;
    });
  }

  printLesson(): void {
    window.print();
  }

  private mapRecommendations(items: any[]): RecommendationItem[] {
    return items.flatMap(item => {
      const kind = item.recommendationType || item.type;
      const actionType = kind === 'COURSE' ? 'START_COURSE'
        : kind === 'RETAKE_QUIZ' ? 'RETAKE_QUIZ'
          : kind === 'SCENARIO' ? 'PLAY_SCENARIO'
            : kind === 'ADVANCED_SCENARIO' ? 'ADVANCED_SCENARIO' : undefined;
      if (!actionType) return [];
      if (actionType === 'PLAY_SCENARIO' || actionType === 'ADVANCED_SCENARIO') {
        return typeof item.targetCode === 'string' && item.targetCode.trim() ? [{ ...item, actionType }] : [];
      }
      return Number.isInteger(item.targetId) && item.targetId > 0 ? [{ ...item, actionType }] : [];
    });
  }

  openRecommendedCourse(rec: RecommendationItem): void {
    if (Number.isInteger(rec.targetId) && rec.targetId! > 0) this.openCourse(rec.targetId!);
  }

  startRecommendedScenario(rec: RecommendationItem): void {
    if (rec.targetCode && this.scenariosList.some(s => s.code === rec.targetCode)) {
      this.activeChallengeContext = null;
      this.setTab('simulator');
      this.startScenario(rec.targetCode);
    } else {
      this.recommendationsError = 'Le scénario recommandé n’est plus disponible.';
    }
  }

  startRecommendedQuiz(rec: RecommendationItem): void {
    if (!Number.isInteger(rec.targetId) || rec.targetId! <= 0) return;
    this.learningService.getCourseDetail(rec.targetId!).pipe(takeUntil(this.destroy$)).subscribe({
      next: result => {
        const quizId = result.success ? result.data?.quizId : undefined;
        if (quizId && quizId > 0) this.startQuiz(quizId);
        else this.recommendationsError = 'Aucun quiz disponible pour ce cours recommandé.';
      },
      error: () => this.recommendationsError = 'Le cours recommandé n’est plus disponible.'
    });
  }

  // ==========================================
  // 7. ÉCRAN G : RADAR DE COMPÉTENCES & RECOMMANDATIONS
  // ==========================================
  loadSkillsAndRecommendations(): void {
    this.loading = true;
    this.recommendationsLoading = true;
    this.skillsError = '';
    this.recommendationsError = '';
    this.learningService.getSkillsMastery().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res.success) {
          this.skillsList = res.data || [];
        } else {
          this.skillsList = [];
          this.skillsError = res.message || 'Les compétences sont momentanément indisponibles.';
        }
      },
      error: err => {
        this.skillsList = [];
        this.skillsError = err?.error?.message || 'Les compétences sont momentanément indisponibles.';
      }
    });

    this.learningService.getRecommendations().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.loading = false;
        this.recommendationsList = res.success ? this.mapRecommendations(res.data || []) : [];
        this.recommendationsLoading = false;
      },
      error: () => {
        this.loading = false;
        this.recommendationsLoading = false;
        this.recommendationsList = [];
        this.recommendationsError = 'Les recommandations sont momentanément indisponibles.';
      }
    });
  }

  sendMentorChatMessage(): void {
    const text = this.mentorInput.trim();
    if (!text || this.mentorLoading) return;

    const historySnapshot = this.mentorMessages
      .slice(-8)
      .map(m => ({ sender: m.sender, text: m.text }));

    const now = new Date();
    const timeStr = now.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });

    this.mentorMessages.push({
      sender: 'user',
      text,
      time: timeStr
    });

    this.mentorInput = '';
    this.mentorLoading = true;
    this.scrollMentorChatToBottom();

    const activeCourseTopic = (this.activeTab === 'lesson' || this.activeTab === 'course')
      ? (this.selectedLesson?.title || this.selectedCourse?.title || undefined)
      : undefined;
    const activeSimTopic = this.activeTab === 'simulator'
      ? (this.currentScenarioStep?.scenarioTitle || undefined)
      : undefined;

    const contextPayload = {
      history: historySnapshot,
      activeTab: this.activeTab,
      currentTopic: activeCourseTopic || activeSimTopic,
      currentAsset: this.activeTab === 'simulator' ? (this.currentScenarioStep?.primaryAsset || undefined) : undefined,
      currentPrice: this.activeTab === 'simulator' ? (this.currentScenarioStep?.currentPrice || undefined) : undefined
    };

    this.learningService.sendMentorMessage(text, contextPayload).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.mentorLoading = false;
        if (res.success && res.data) {
          const resp = res.data;
          this.currentTraderPersona = resp.traderPersona || '';
          const cleaned = String(resp.mentorReply || '')
            .replace(/\*\*(.*?)\*\*/g, '$1')
            .replace(/`([^`]+)`/g, '$1')
            .replace(/^#{1,4}\s+/gm, '')
            .trim() || 'Analyse générée.';
          this.mentorMessages.push({
            sender: 'mentor',
            text: cleaned,
            time: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
            persona: resp.traderPersona
          });
          if (Array.isArray(resp.suggestedFollowUps) && resp.suggestedFollowUps.length) {
            this.mentorFollowUps = resp.suggestedFollowUps;
          }
          this.scrollMentorChatToBottom();
        } else {
          this.mentorMessages.push({
            sender: 'mentor',
            text: 'Désolé, une anomalie temporaire est survenue. Veuillez reformuler.',
            time: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
          });
          this.scrollMentorChatToBottom();
        }
      },
      error: () => {
        this.mentorLoading = false;
        this.mentorMessages.push({
          sender: 'mentor',
          text: 'Connexion temporairement indisponible au service de mentorat IA.',
          time: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
        });
        this.scrollMentorChatToBottom();
      }
    });
  }

  private scrollMentorChatToBottom(): void {
    setTimeout(() => {
      const el = this.mentorChatStream?.nativeElement;
      if (el) {
        el.scrollTo({ top: el.scrollHeight, behavior: 'smooth' });
      }
    }, 60);
  }

  sendQuickMentorPrompt(prompt: string): void {
    this.mentorInput = prompt;
    this.sendMentorChatMessage();
  }

  clearMentorChat(): void {
    this.mentorMessages = [
      {
        sender: 'mentor',
        text: 'Nouvelle session ouverte. Posez une question sur votre profil, vos graphiques ou demandez un calcul chiffré (Position Sizing, Ratio R:R).',
        time: 'Maintenant'
      }
    ];
    this.mentorFollowUps = [
      'Fais le bilan complet de mon profil et mes scores',
      'Calcule ma taille de position avec 10000€, 1.5% risque, entrée 120, stop 114',
      'Explique le carnet d\'ordres, le spread et le slippage'
    ];
  }

  // ==========================================
  // 8. ÉCRAN H : CERTIFICAT, LEADERBOARD & DÉFIS
  // ==========================================
  loadCertificateAndLeaderboard(): void {
    this.loading = true;
    const pathId = this.selectedPath?.id;
    if (!pathId) {
      this.certificateData = null;
      this.certificateUnlocked = false;
      this.loading = false;
      return;
    }

    if (this.selectedPath?.certified || this.selectedPath?.completed) {
      this.loadCertificateForPath(pathId);
    } else {
      this.certificateData = null;
      this.certificateUnlocked = false;
    }

    this.learningService.getLeaderboard().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res.success && res.data) this.leaderboardList = res.data;
      }
    });

    this.learningService.getChallenges().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.loading = false;
        if (res.success && res.data) this.challengesList = res.data;
      },
      error: () => {
        this.loading = false;
      }
    });
  }

  private loadCertificateForPath(pathId: number): void {
    this.learningService.getCertificate(pathId).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (res.success && res.data) {
          this.certificateData = res.data;
          this.certificateUnlocked = true;
        } else {
          this.certificateData = null;
          this.certificateUnlocked = false;
        }
      },
      error: () => {
        this.certificateData = null;
        this.certificateUnlocked = false;
      }
    });

  }

  // ==========================================
  // 9. NOUVEAUTÉS : SIMULATEUR DE STRATÉGIES & EXERCICES CHIFFRÉS
  // ==========================================
  runDcaSimulation(): void {
    const monthly = Number(this.dcaMonthly);
    const months = Number(this.dcaMonths);
    if (!Number.isFinite(monthly) || monthly <= 0 || !Number.isInteger(months) || months <= 0) {
      this.dcaResults = null;
      return;
    }
    const totalInvested = monthly * months;

    let basePrice = 100;
    if (this.dcaAsset === 'CAC40') basePrice = 7500;
    else if (this.dcaAsset === 'SP500') basePrice = 5000;
    else if (this.dcaAsset === 'GOLD') basePrice = 2000;
    else if (this.dcaAsset === 'BTC') basePrice = 60000;

    const lumpSumUnits = totalInvested / basePrice;
    let dcaTotalUnits = 0;
    let currentPrice = basePrice;
    const points: { month: number; dcaVal: number; lumpVal: number; invested: number }[] = [];
    const dcaNav = 1;
    let dcaFundNav = dcaNav;
    let dcaFundUnits = 0;
    let dcaPeak = dcaNav;
    let lumpPeak = 1;
    let dcaMaxDrawdown = 0;
    let lumpSumMaxDrawdown = 0;

    for (let m = 1; m <= months; m++) {
      const purchasePrice = currentPrice;
      const contributionUnits = monthly / dcaFundNav;
      dcaFundUnits += contributionUnits;
      let monthlyReturn = 0.008;
      if (this.dcaScenario === 'bull_volatile') {
        const cycle = Math.sin(m * 0.7) * 0.05;
        monthlyReturn = 0.012 + cycle;
      } else if (this.dcaScenario === 'crash_recovery') {
        if (m >= 3 && m <= 6) {
          monthlyReturn = -0.09;
        } else if (m >= 7 && m <= 14) {
          monthlyReturn = 0.045;
        } else {
          monthlyReturn = 0.01;
        }
      } else {
        monthlyReturn = Math.sin(m * 1.1) * 0.035;
      }

      dcaFundNav *= (1 + monthlyReturn);
      currentPrice = Math.max(0.01, currentPrice * (1 + monthlyReturn));
      const unitsBought = monthly / purchasePrice;
      dcaTotalUnits += unitsBought;

      const dcaCurrentVal = Math.round(dcaTotalUnits * currentPrice);
      const lumpCurrentVal = Math.round(lumpSumUnits * currentPrice);
      const cumInvested = monthly * m;
      dcaPeak = Math.max(dcaPeak, dcaFundNav);
      lumpPeak = Math.max(lumpPeak, currentPrice / basePrice);
      dcaMaxDrawdown = Math.max(dcaMaxDrawdown, (dcaPeak - dcaFundNav) / dcaPeak);
      lumpSumMaxDrawdown = Math.max(lumpSumMaxDrawdown, (lumpPeak - currentPrice / basePrice) / lumpPeak);

      points.push({
        month: m,
        dcaVal: dcaCurrentVal,
        lumpVal: lumpCurrentVal,
        invested: cumInvested
      });
    }

    const dcaFinalValue = Math.round(dcaTotalUnits * currentPrice);
    const lumpSumFinalValue = Math.round(lumpSumUnits * currentPrice);
    const dcaPru = dcaTotalUnits > 0 ? Number((totalInvested / dcaTotalUnits).toFixed(2)) : 0;
    const lumpSumPru = basePrice;
    const dcaGainPercent = totalInvested > 0 ? Number((((dcaFinalValue - totalInvested) / totalInvested) * 100).toFixed(1)) : 0;
    const lumpSumGainPercent = totalInvested > 0 ? Number((((lumpSumFinalValue - totalInvested) / totalInvested) * 100).toFixed(1)) : 0;

    this.dcaResults = {
      totalInvested,
      dcaFinalValue,
      lumpSumFinalValue,
      dcaPru,
      lumpSumPru,
      dcaGainPercent,
      lumpSumGainPercent,
      dcaMaxDrawdown: Number((dcaMaxDrawdown * 100).toFixed(2)),
      lumpSumMaxDrawdown: Number((lumpSumMaxDrawdown * 100).toFixed(2)),
      chartPoints: points
    };
  }

  runRiskRewardCalculation(): void {
    const capital = Number(this.rrCapital);
    const riskPct = Number(this.rrRiskPercent);
    const entry = Number(this.rrEntryPrice);
    const sl = Number(this.rrStopLoss);
    const tp = Number(this.rrTakeProfit);
    const winRate = Number(this.rrWinRate);
    const validPositive = [capital, riskPct, entry, sl, tp].every(v => Number.isFinite(v) && v > 0);
    const validDirection = this.rrDirection === 'LONG' ? sl < entry && tp > entry : sl > entry && tp < entry;
    if (!validPositive || capital < 100 || riskPct > 100 || !Number.isFinite(winRate) || winRate < 0 || winRate > 100 || !validDirection) {
      this.rrResults = null;
      this.rrErrorMessage = 'Saisissez des valeurs positives. Pour un LONG, le stop doit être sous l’entrée et l’objectif au-dessus ; inversement pour un SHORT.';
      return;
    }
    this.rrErrorMessage = '';

    const maxRiskAmount = Number(((capital * riskPct) / 100).toFixed(2));
    const riskPerShare = Number((this.rrDirection === 'LONG' ? entry - sl : sl - entry).toFixed(2));
    const positionSize = Math.floor(maxRiskAmount / riskPerShare);
    const actualRiskAmount = Number((positionSize * riskPerShare).toFixed(2));
    const totalPositionValue = Number((positionSize * entry).toFixed(2));
    const gainPerShare = Number((this.rrDirection === 'LONG' ? tp - entry : entry - tp).toFixed(2));
    const potentialGainAmount = Number((positionSize * gainPerShare).toFixed(2));
    const ratio = riskPerShare > 0 ? Number((gainPerShare / riskPerShare).toFixed(2)) : 0;

    const winRateFrac = winRate / 100;
    const lossRateFrac = 1 - winRateFrac;
    const expectancyPerTrade = Number(((winRateFrac * potentialGainAmount) - (lossRateFrac * actualRiskAmount)).toFixed(2));

    const monteCarloTrades: { tradeNo: number; outcome: 'WIN' | 'LOSS'; pnl: number; balance: number }[] = [];
    const runs = 1000;
    const tradesPerRun = 100;
    let profitableRuns = 0;
    let finalBalanceSum = 0;
    let worstMaxDrawdownPercent = 0;
    for (let run = 0; run < runs; run++) {
      let balance = capital;
      let peak = balance;
      let maxDrawdown = 0;
      for (let trade = 1; trade <= tradesPerRun; trade++) {
        const isWin = Math.random() < winRateFrac;
        const pnl = isWin ? potentialGainAmount : -actualRiskAmount;
        balance = Math.max(0, balance + pnl);
        peak = Math.max(peak, balance);
        if (peak > 0) maxDrawdown = Math.max(maxDrawdown, (peak - balance) / peak);
        if (run === 0 && trade <= 20) monteCarloTrades.push({ tradeNo: trade, outcome: isWin ? 'WIN' : 'LOSS', pnl: Number(pnl.toFixed(2)), balance: Number(balance.toFixed(2)) });
        if (balance === 0) break;
      }
      if (balance > capital) profitableRuns++;
      finalBalanceSum += balance;
      worstMaxDrawdownPercent = Math.max(worstMaxDrawdownPercent, maxDrawdown * 100);
    }

    this.rrResults = {
      maxRiskAmount,
      riskPerShare,
      positionSize,
      totalPositionValue,
      potentialGainAmount,
      ratio,
      expectancyPerTrade,
      monteCarloTrades,
      monteCarloRuns: runs,
      monteCarloTradesPerRun: tradesPerRun,
      probabilityOfProfit: Number((profitableRuns / runs * 100).toFixed(1)),
      averageFinalBalance: Number((finalBalanceSum / runs).toFixed(2)),
      worstMaxDrawdownPercent: Number(worstMaxDrawdownPercent.toFixed(1))
    };
  }

  submitPracticalExercise(ex: any): void {
    const answer = Number(ex.userAnswer);
    if (!Number.isFinite(answer) || answer < 0 || ex.isSubmitting) return;
    ex.isSubmitting = true;
    ex.feedbackMessage = '';

    // Définition de la correction académique locale (fallback autonome et immédiat)
    const localCorrections: Record<string, { expected: number; tolerance: number; xp: number; formula: string; expl: string }> = {
      'POSITION_SIZING_01': {
        expected: 125,
        tolerance: 0,
        xp: 35,
        formula: 'Risque Total = 50 000 € × 1,5% = 750 €\nRisque par action = 120 € - 114 € = 6 €\nTaille = 750 € / 6 € = 125 actions',
        expl: 'Parfait ! En achetant exactement 125 actions NVIDIA, votre perte maximale en cas de déclenchement du stop-loss à 114 € sera de 125 × 6 € = 750 €, soit rigoureusement vos 1,5% de capital alloué.'
      },
      'RISK_REWARD_01': {
        expected: 3,
        tolerance: 0.1,
        xp: 25,
        formula: 'Risque (R) = 1,0820 - 1,0780 = 40 pips (0,0040)\nGain Espéré = 1,0940 - 1,0820 = 120 pips (0,0120)\nRatio R:R = 120 / 40 = 3 (ou 1:3)',
        expl: 'Excellent ! Votre ratio de 3:1 signifie que vous visez 3 fois votre risque initial. Avec ce ratio, un taux de réussite de seulement 33% suffit pour être rentable à long terme.'
      },
      'ORDER_BOOK_VWAP_01': {
        expected: 100.50,
        tolerance: 0.05,
        xp: 45,
        formula: 'Total Déboursé = (500 × 100 €) + (500 × 100,50 €) + (500 × 101 €) = 50 000 + 50 250 + 50 500 = 150 750 €\nVWAP = 150 750 € / 1 500 actions = 100,50 €',
        expl: 'Brillant ! Le prix moyen pondéré (VWAP) est de 100,50 €. Vous constatez l\'effet du slippage : votre ordre a consommé plusieurs lignes du carnet vendeur, augmentant le coût moyen d\'exécution.'
      }
    };

    const localCheck = localCorrections[ex.code];

    this.learningService.submitPracticalExercise(ex.code, answer).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        ex.isSubmitting = false;
        if (!res.success || !res.data) {
          this.applyLocalExerciseCheck(ex, answer, localCheck);
          return;
        }
        ex.isCorrect = res.data.correct;
        ex.isSubmitted = true;
        ex.xpAwarded = res.data.xpAwarded;
        if (res.data.correct) {
          ex.feedbackMessage = res.data.feedback || `✓ Réponse exacte ! Calcul validé (+${localCheck?.xp || 35} XP).`;
          ex.explanation = res.data.explanation || (localCheck ? `${localCheck.expl}\n\n[Détail du Calcul et Formule]\n${localCheck.formula}` : '');
          this.showToast(res.data.xpAwarded > 0 ? `Exercice validé : +${res.data.xpAwarded} XP.` : 'Exercice déjà validé.');
          this.loadUserProgressAndBadges();
        } else {
          ex.xpAwarded = 0;
          ex.feedbackMessage = localCheck
            ? `❌ Résultat saisi (${answer} ${ex.unit}) incorrect. La bonne réponse attendue est : ${localCheck.expected} ${ex.unit}.`
            : (res.data.feedback || 'Réponse incorrecte.');
          ex.explanation = localCheck
            ? `💡 Comprendre la méthode de calcul :\n\n${localCheck.formula}\n\n${localCheck.expl}`
            : (res.data.explanation || '');
        }
      },
      error: () => {
        // En cas d'absence d'endpoint backend ou d'erreur réseau, évaluation pédagogique locale directe
        ex.isSubmitting = false;
        this.applyLocalExerciseCheck(ex, answer, localCheck);
      }
    });
  }

  private applyLocalExerciseCheck(ex: any, answer: number, check: any): void {
    if (!check) {
      ex.isSubmitted = true;
      ex.isCorrect = false;
      ex.feedbackMessage = 'Exercice non reconnu.';
      return;
    }

    const isMatch = Math.abs(answer - check.expected) <= (check.tolerance || 0);
    ex.isSubmitted = true;
    ex.isCorrect = isMatch;

    if (isMatch) {
      ex.xpAwarded = check.xp;
      ex.feedbackMessage = `✓ Réponse exacte ! Calcul validé (+${check.xp} XP).`;
      ex.explanation = `${check.expl}\n\n[Détail du Calcul et Formule]\n${check.formula}`;
      this.showToast(`Exercice pratique validé : +${check.xp} XP !`);
    } else {
      ex.xpAwarded = 0;
      ex.feedbackMessage = `❌ Résultat saisi (${answer} ${ex.unit}) incorrect. La bonne réponse attendue est : ${check.expected} ${ex.unit}.`;
      ex.explanation = `💡 Comprendre la méthode de calcul :\n\n${check.formula}\n\n${check.expl}`;
    }
  }

  resetPracticalExercise(ex: any): void {
    ex.userAnswer = null;
    ex.isSubmitted = false;
    ex.isCorrect = false;
    ex.xpAwarded = 0;
    ex.explanation = '';
    ex.feedbackMessage = '';
  }

  loadPracticalExerciseProgress(): void {
    this.learningService.getPracticalExerciseProgress().pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        if (!res.success || !res.data) return;
        for (const state of res.data) {
          const exercise = this.practicalExercises.find(item => item.code === state.exerciseCode);
          if (exercise && state.completed) {
            exercise.isCorrect = true;
            exercise.isSubmitted = true;
            exercise.xpAwarded = state.xpAwarded;
            exercise.feedbackMessage = 'Exercice déjà validé.';
          }
        }
      }
    });
  }

  get dcaChartScale(): number {
    if (!this.dcaResults?.chartPoints.length) return 1;
    return Math.max(...this.dcaResults.chartPoints.map(p => Math.max(p.dcaVal, p.lumpVal))) * 1.15;
  }

  getFilteredAssetClasses() {
    if (this.selectedAssetCategory === 'ALL') {
      return this.assetClassesCatalog;
    }
    return this.assetClassesCatalog.filter(a => a.code === this.selectedAssetCategory);
  }
}

// Helper function hex -> rgb pour Chart.js transparence
function hexToRgb(hex: string): string {
  const r = parseInt(hex.slice(1, 3), 16);
  const g = parseInt(hex.slice(3, 5), 16);
  const b = parseInt(hex.slice(5, 7), 16);
  return r + ', ' + g + ', ' + b;
}
