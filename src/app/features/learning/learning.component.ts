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
  coachExplanationTitle = 'Session Briefing';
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
      missionName: 'Flash Crash Mission — Save your Capital',
      asset: 'EUR/USD',
      seed: 42,
      initialCapital: 10000,
      teamCapital: 11420.50,
      currentStep: 3,
      totalSteps: 3,
      currentPrice: 1.0845,
      recentPrices: [1.0820, 1.0810, 1.0790, 1.0830, 1.0845],
      currentStepSituation: 'Mission accomplished: the liquidity storm was weathered with rigorous risk management.',
      currentDrawdownPercent: 1.8,
      availableChoices: [],
      decisionHistory: [
        {
          decisionId: 'D-1',
          stepIndex: 1,
          choiceId: 'C-1',
          action: 'BUY',
          label: 'Anticipatory buy with a strict Stop-Loss at 1.0780',
          traderRationale: 'Technical breakout confirmed in the order book',
          riskManagerDecision: 'APPROVED',
          executedPrice: 1.0810,
          stepPnl: 340,
          ruleMet: true,
          explanation: 'Excellent entry on a support bounce.'
        },
        {
          decisionId: 'D-2',
          stepIndex: 2,
          choiceId: 'C-2',
          action: 'HOLD',
          label: 'Holding the position through high volatility',
          traderRationale: 'Continuation of the uptrend',
          riskManagerDecision: 'APPROVED',
          executedPrice: 1.0820,
          stepPnl: 480,
          ruleMet: true,
          explanation: 'Patience rewarded and risk management under control.'
        },
        {
          decisionId: 'D-3',
          stepIndex: 3,
          choiceId: 'C-3',
          action: 'SELL',
          label: 'Final profit-taking at the institutional target',
          traderRationale: 'Full exit before the ECB announcement',
          riskManagerDecision: 'APPROVED',
          executedPrice: 1.0845,
          stepPnl: 600,
          ruleMet: true,
          explanation: 'Profit target successfully secured.'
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
        scoringFormula: 'Score = (Discipline × 40%) + (Risk × 30%) + (PnL × 30%)',
        penaltiesApplied: [],
        whatWentWell: [
          'Excellent coordination between the Trader and the Risk Manager on every action.',
          'Stop-Loss systematically placed before every capital commitment.',
          'Methodical profit-taking as soon as the hedging target was reached.'
        ],
        mistakesMade: [],
        whyExplanation: 'Your pair showed exemplary rigour, worthy of a professional institutional trading desk.',
        howToImprove: [
          'In your next sessions, try to fine-tune your exit timing by a few seconds to reduce the spread paid to the market.'
        ]
      },
      recentChat: [],
      timestamp: new Date().toISOString()
    };
    this.showToast('🏆 Demo enabled: Team Victory Screen!');
  }

  revealLessonHint(): void {
    this.lessonMissionHint = 'Hint: Watch the gap between the best Bid (buyer) and the best Ask (seller). An oversized market order consumes several levels of the order book (slippage).';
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
    { id: 1, code: 'POSITION_SIZING_01', title: 'Position Sizing & Money Management Calculation', difficulty: 'Intermediate', category: 'RISK_MANAGEMENT', scenario: 'Capital of €50,000, maximum risk of 1.5%, NVIDIA entry at €120 and stop-loss at €114.', question: 'How many whole shares can be bought without exceeding the risk budget?', unit: 'shares', xpAwarded: 0, explanation: '', userAnswer: null as number | null, isSubmitted: false, isCorrect: false, isSubmitting: false, feedbackMessage: '' },
    { id: 2, code: 'RISK_REWARD_01', title: 'Risk / Reward Ratio & Break-even Calculation', difficulty: 'Beginner', category: 'TECHNICAL_ANALYSIS', scenario: 'Long EUR/USD position at 1.0820, stop-loss at 1.0780 and take-profit at 1.0940.', question: 'What is the reward-to-risk multiple?', unit: 'R', xpAwarded: 0, explanation: '', userAnswer: null as number | null, isSubmitted: false, isCorrect: false, isSubmitting: false, feedbackMessage: '' },
    { id: 3, code: 'ORDER_BOOK_VWAP_01', title: 'Order Book Absorption & Real Slippage', difficulty: 'Advanced', category: 'MARKET_BASICS', scenario: 'A market buy of 1,500 shares consumes 500 shares at €100, 500 at €100.50 and 500 at €101.', question: 'What is the volume-weighted average execution price (VWAP)?', unit: '€', xpAwarded: 0, explanation: '', userAnswer: null as number | null, isSubmitted: false, isCorrect: false, isSubmitting: false, feedbackMessage: '' }
  ];

  // Matrice Comparative des Actifs Financiers (Enrichissement du cours des Actifs)
  selectedAssetCategory: 'ALL' | 'EQUITIES' | 'BONDS' | 'COMMODITIES' | 'FOREX' | 'CRYPTO' = 'ALL';
  showAssetMatrix = false;
  assetClassesCatalog = [
    {
      code: 'EQUITIES',
      name: 'Corporate Shares (Equities)',
      type: 'Ownership Security',
      riskLevel: 'Moderate to High (3/5)',
      expectedReturn: '7% to 10% / year (historical)',
      liquidity: 'Very High (Global exchanges)',
      tradingHours: 'Exchange hours (e.g. 9:00 am - 5:30 pm)',
      advantages: 'Share in profits (dividends), capital appreciation, immediate liquidity.',
      risks: 'Market volatility, sector economic risk, company bankruptcy.',
      instrumentExamples: 'NVIDIA, Apple, LVMH, ETF S&P 500'
    },
    {
      code: 'BONDS',
      name: 'Bonds (Fixed Income)',
      type: 'Debt Security',
      riskLevel: 'Low to Moderate (1 to 2/5)',
      expectedReturn: '3% to 5% / year (coupons)',
      liquidity: 'High (Over-the-counter OTC market)',
      tradingHours: 'Interbank sessions (9:00 am - 6:00 pm)',
      advantages: 'Regular coupons, repayment of principal at maturity, a cushion during an equity crash.',
      risks: 'Interest rate sensitivity (duration), inflation eroding the real return, issuer default risk.',
      instrumentExamples: 'US Treasuries (10Y T-Note), French OATs, German Bunds'
    },
    {
      code: 'COMMODITIES',
      name: 'Commodities',
      type: 'Real Assets & Futures Contracts',
      riskLevel: 'Moderate to High (3 to 4/5)',
      expectedReturn: 'Cyclical / Inflation protection',
      liquidity: 'High on Futures (CME, ICE)',
      tradingHours: 'Near-continuous 23h/24 (Sunday to Friday)',
      advantages: 'Excellent hedge against inflation shocks and geopolitical crises, uncorrelated with equities.',
      risks: 'Contango / Backwardation when rolling contracts (roll cost), strong geopolitical dependence.',
      instrumentExamples: 'Physical gold / XAUUSD, Brent crude, Copper, Wheat'
    },
    {
      code: 'FOREX',
      name: 'Currency Market (Forex)',
      type: 'Currency Pairs',
      riskLevel: 'High with leverage (4/5)',
      expectedReturn: 'Speculation & Rate differentials',
      liquidity: 'The most liquid market in the world ($7.5 trillion/day)',
      tradingHours: '24/5 from Sunday 11 pm to Friday 11 pm',
      advantages: 'Instant execution, zero commission on institutional spreads, opportunities in rising and falling markets.',
      risks: 'Dangerous leverage, surprise central bank interventions, slippage risk during announcements.',
      instrumentExamples: 'EUR/USD, USD/JPY, GBP/USD'
    },
    {
      code: 'CRYPTO',
      name: 'Crypto-Assets & Digital Finance',
      type: 'Decentralised Digital Asset',
      riskLevel: 'Very High (5/5)',
      expectedReturn: 'Asymmetric / High growth',
      liquidity: 'High on global platforms',
      tradingHours: 'Continuous trading 24/7, 365 days a year',
      advantages: 'Technological innovation, decentralised digital store of value (Bitcoin), DeFi ecosystems and Smart Contracts (Ethereum).',
      risks: 'Extreme volatility (drawdowns of -70% possible), technology and custody risk, regulatory changes.',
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
      text: 'Hello! I am your TradeX Pro AI Mentor. I draw on your actual diagnostic, your quiz/simulation results and the context of your session. Ask me a technical question, request your review or a position size calculation.',
      time: 'Maintenant'
    }
  ];
  mentorFollowUps: string[] = [
    'Give me a full review of my profile and my scores',
    'Calculate my position size with €10000, 1.5% risk, entry 120, stop 114',
    'Explain the order book, the spread and slippage'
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
    const chartSummary = `${step.scenarioTitle || 'Simulation'} | Asset ${step.primaryAsset} @ ${step.currentPrice} | Step ${step.stepIndex}/${step.totalSteps}`;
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
    this.coachExplanationTitle = `Session Briefing — Step ${this.currentScenarioStep.stepIndex}/${this.currentScenarioStep.totalSteps}`;

    const req = this.buildSimulatorCoachContext('BRIEFING');
    this.voiceCopilotService.askSimulatorCoach(req).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => this.applySimulatorCoachResponse(res),
      error: () => {
        this.coachLoading = false;
        this.coachErrorMsg = 'Unable to reach the Coach IA.';
      }
    });
  }

  explainCurrentChart(): void {
    if (!this.currentScenarioStep) return;
    this.stopCoachVoice();
    this.coachErrorMsg = '';
    this.coachLoading = true;
    this.coachExplanationTitle = 'Chart Analysis';

    const req = this.buildSimulatorCoachContext('EXPLAIN_CHART');
    this.voiceCopilotService.askSimulatorCoach(req).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => this.applySimulatorCoachResponse(res),
      error: () => {
        this.coachLoading = false;
        this.coachErrorMsg = 'Unable to reach the Coach IA.';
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
    this.coachExplanationTitle = `Question: "${q}"`;
    this.coachInputQuestion = '';

    const req = this.buildSimulatorCoachContext('ASK', q);
    this.voiceCopilotService.askSimulatorCoach(req).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => this.applySimulatorCoachResponse(res),
      error: () => {
        this.coachLoading = false;
        this.coachErrorMsg = 'Unable to reach the Coach IA.';
      }
    });
  }

  private reactToLearnerDecision(choiceLabel: string, feedbackData: any): void {
    if (!this.currentScenarioStep) return;
    this.coachExplanationTitle = `Analysis of your decision — Step ${this.currentScenarioStep.stepIndex}`;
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
        text: 'Hello Trader. I am your TradeX Voice Copilot. Ask me a question by voice or choose a quick scenario below.',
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
      this.voiceErrorMsg = 'Your browser does not support speech recognition. Please use Chrome or Edge.';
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
        this.voiceErrorMsg = 'Connection error. Please check the backend.';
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
        console.error('Chart.js unavailable:', e);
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
        this.recommendationsError = 'Recommendations are temporarily unavailable.';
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
        this.errorMessage = err.error?.message || 'Error loading paths.';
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
          this.errorMessage = res.message || 'Unable to load your path progress.';
        }
      },
      error: err => {
        this.errorMessage = err.error?.message || 'Unable to load your path progress.';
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
          this.showToast('Enrolment confirmed! Opening Course #1...');
          this.learningService.getPaths().pipe(takeUntil(this.destroy$)).subscribe(pathsRes => {
            if (pathsRes.success && pathsRes.data) {
              this.paths = pathsRes.data;
              const p = this.paths.find(x => x.id === pathId);
              const targetCourseId = p?.courses?.[0]?.id;
              if (targetCourseId) this.openCourse(targetCourseId);
              else this.errorMessage = 'This path has no available courses.';
            }
          });
        }
      },
      error: err => {
        this.loading = false;
        const msg = err.error?.message || '';
        if (msg.includes('already enrolled') || msg.includes('deja inscrit') || msg.includes('déjà inscrit')) {
          this.showToast('You are already enrolled. Open a course from the path.');
        } else {
          this.errorMessage = msg || 'Unable to enrol in the path.';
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
            this.errorMessage = 'No published courses available at the moment.';
          }
        },
        error: () => {
          this.loading = false;
          this.errorMessage = 'Unable to load the available courses.';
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
        this.errorMessage = err.error?.message || 'Unable to open the course.';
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
          this.lessonCoachMessage = `Hello Trader. We are studying "${this.selectedLesson?.title || 'this concept'}". Observe the mission situation, answer the interactive challenge or ask me for a hint at any time.`;
          const pId = this.selectedLesson!.pathId || (this.selectedCourse && this.selectedCourse.pathId) || 1;
          this.learningService.enrollPath(pId).subscribe({ next: () => {}, error: () => {} });
        }
      },
      error: err => {
        this.loading = false;
        this.errorMessage = err.error?.message || 'Unable to load the lesson.';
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
            this.showToast('Lesson completed successfully! +50 XP awarded.');
            if (this.selectedCourse) {
              this.openCourse(this.selectedCourse.id);
            }
          }
        },
        error: err => {
          this.completingLesson = false;
          this.errorMessage = err.error?.message || 'Error during validation.';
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
      this.errorMessage = 'No module selected to start the quiz.';
      return;
    }

    this.loading = true;
    this.errorMessage = '';

    this.learningService.getCourseDetail(courseId).pipe(takeUntil(this.destroy$)).subscribe({
      next: res => {
        this.loading = false;
        if (!res.success || !res.data) {
          this.errorMessage = res.message || 'Unable to load the module.';
          return;
        }

        this.selectedCourse = this.normalizeCourseDetail(res.data);
        const quizId = this.selectedCourse.quizId || this.selectedCourse.quiz?.id;
        if (!quizId) {
          this.errorMessage = 'No assessment quiz is configured for this module.';
          return;
        }

        this.startQuiz(quizId);
      },
      error: err => {
        this.loading = false;
        this.errorMessage = err.error?.message || 'Unable to load the module quiz.';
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
        this.errorMessage = msg || 'Unable to start the quiz.';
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
      this.errorMessage = `Please answer all the questions before submitting (${answeredCount}/${questionsList.length} answered).`;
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
            this.showToast(`Congratulations! Quiz passed with ${normalizedResult.score}% (+${normalizedResult.xpEarned} XP)`);
            if (this.selectedCourse) {
              this.openCourse(this.selectedCourse.id);
            }
          } else {
            this.showToast(`Quiz completed: Score ${normalizedResult.score}%. Review your mistakes below.`);
          }
          this.loadUserProgressAndBadges();
          this.loadQuizHistory();
          this.loadMistakes();
        }
      },
      error: err => {
        this.quizSubmitting = false;
        this.errorMessage = err.error?.message || 'Error while submitting the quiz.';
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
      return 'Not answered';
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
          this.attemptResultError = res?.message || 'Attempt result unavailable.';
        }
      },
      error: err => {
        this.attemptResultLoading = false;
        if (err?.status === 404) {
          this.attemptResultError = `Attempt #${attemptId} not found.`;
          sessionStorage.removeItem(this.LAST_ATTEMPT_KEY);
        } else if (err?.status === 403) {
          this.attemptResultError = 'Access denied: you can only view your own quiz attempts.';
        } else if (err?.status === 0) {
          this.attemptResultError = 'Server unreachable. Unable to load the corrections.';
        } else {
          this.attemptResultError = err?.error?.message || 'Unable to retrieve the corrections for this attempt.';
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
          ? 'Server unreachable while loading the mistake log.'
          : (err?.error?.message || 'Unable to load your mistakes.');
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
        this.errorMessage = err.error?.message || 'Unable to load the scenarios.';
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
          this.errorMessage = res.message || 'Unable to start the session.';
          return;
        }

        const sid = res.data.id ?? res.data.sessionId;
        if (!sid) {
          this.scenarioLoading = false;
          this.errorMessage = 'The server did not return the session identifier.';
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
          this.showToast(`Resuming session in progress #${activeSid}...`);
          this.loadScenarioStep(activeSid);
        } else {
          this.errorMessage = msg || 'Unable to start the session.';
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
          this.errorMessage = res.message || 'The server did not return the session step.';
        }
      },
      error: err => {
        this.scenarioLoading = false;
        const msg = err.error?.message || '';
        if (msg.includes('POST /finish') || msg.includes('finaliser la session') || msg.includes('finalising the session')) {
          this.completeScenario();
        } else {
          this.errorMessage = msg || 'Error loading the step.';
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
              ? 'Account liquidated (>80% loss). Closing and debriefing in progress...'
              : 'Final step completed! Calculating the final review...');
            this.completeScenario();
          } else {
            const pnlStr = res.data.resultPnl != null ? ` (PnL: ${res.data.resultPnl >= 0 ? '+' : ''}${res.data.resultPnl} EUR)` : '';
            this.showToast(`Order executed at ${res.data.executedPrice || ''}${pnlStr} • ${res.data.feedbackMessage || 'Step completed'}`);
            this.loadScenarioStep(this.currentScenarioSessionId!);
          }
        }
      },
      error: err => {
        this.scenarioSubmitting = false;
        this.errorMessage = err.error?.message || 'Error while sending the order.';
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
      this.orderBookExecutionToast = `Buy order executed @ ${executedPrice || bestAsk?.price} • Liquidity absorbed at the Best Ask`;
    } else if (upper.includes('VENTE') || upper.includes('SELL') || upper.includes('SHORT')) {
      this.lastOrderBookAction = 'SELL';
      const bestBid = this.orderBook.bids[0];
      if (bestBid) {
        bestBid.executedFlash = true;
        bestBid.size = Math.max(500, Math.round(bestBid.size * 0.4));
      }
      this.orderBookExecutionToast = `Sell order executed @ ${executedPrice || bestBid?.price} • Liquidity absorbed at the Best Bid`;
    } else {
      this.lastOrderBookAction = 'WAIT';
      this.orderBookExecutionToast = 'Neutral position • Stable order book';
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
    const feedback = data.feedbackMessage || (isWin ? 'Technically sound decision, in line with market rules.' : 'High-risk decision.');

    this.stopCoachVoice();
    this.coachExplanationTitle = isWin ? `Winning Decision (${pnlFormatted})` : `Risky Decision (${pnlFormatted})`;

    let spoken: string;
    let display: string;

    if (isWin) {
      spoken = `Well done, Trader! Order executed cleanly. ${feedback} Your position shows a gain of ${Math.round(pnl)} euros. You stayed disciplined.`;
      display = `Coach Debrief — Well-managed decision:\n\n• Financial result: ${pnlFormatted}\n• Technical analysis: ${feedback}\n• Rule validated: Optimal positioning and capital preservation.`;
    } else {
      spoken = `Careful, Trader! ${feedback} This decision results in a loss of ${Math.abs(Math.round(pnl))} euros. Look at the invalidation on the chart — it is a great learning moment.`;
      display = `Coach Debrief — Area for improvement:\n\n• Financial result: ${pnlFormatted}\n• Gap identified: ${feedback}\n• Mentor's advice: Wait for clear confirmation and always protect your position with a suitable Stop-Loss.`;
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
          this.showToast(`Session closed: Score ${res.data.finalScore}/100 (+${res.data.xpEarned} XP)`);
          const finalSpoken = `Trading session complete! You scored ${res.data.finalScore} out of 100 and earned ${res.data.xpEarned} experience points. ${res.data.passed ? 'Congratulations on your rigour and market discipline!' : 'Keep training on risk management and the Stop-Loss — you are making progress.'}`;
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
        this.errorMessage = err.error?.message || 'Error while closing the session.';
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
        headline: 'Keep up your practical progress',
        reason: 'Follow up with a targeted workshop to anchor your reflexes.',
        actionType: 'SCENARIO',
        targetCode: 'EXERCISE_RISK_SIZING',
        actionLabel: 'Risk Management Workshop →'
      };
    }
    const riskScore = c.riskManagementScore ?? 100;
    const discScore = c.disciplineScore ?? 100;
    if (c.liquidated || riskScore < 70) {
      return {
        headline: 'Priority focus: position sizing & Stop-Loss',
        reason: 'Your capital protection can be strengthened. This practical exercise trains you to set the exact position size.',
        actionType: 'EXERCISE',
        targetCode: 'EXERCISE_RISK_SIZING',
        actionLabel: 'Practise Risk Sizing →'
      };
    }
    if (discScore < 70) {
      return {
        headline: 'Priority focus: reading the order book & entry timing',
        reason: 'Waiting for liquidity confirmation before entering clearly improves your discipline.',
        actionType: 'EXERCISE',
        targetCode: 'EXERCISE_BREAKOUT_CONFIRMATION',
        actionLabel: 'Practise Breakout Validation →'
      };
    }
    return {
      headline: 'Excellent mastery! Move on to the next dynamic scenario.',
      reason: 'Your discipline and risk indicators are solid. Test your reactivity against a multi-step trend.',
      actionType: 'SCENARIO',
      targetCode: 'SIMULATION_TREND_FOLLOWING',
      actionLabel: 'Launch Trend Following →'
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
        this.showToast('Session abandoned. You can start a new exercise.');
        this.loadSimulationHistory();
      },
      error: () => {
        this.scenarioLoading = false;
        this.errorMessage = 'Unable to abandon the session. It has been kept so you can try again.';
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
          this.errorMessage = res.message || 'Unable to start the exercise.';
          return;
        }

        const sid = res.data.id ?? res.data.sessionId;
        if (!sid) {
          this.scenarioLoading = false;
          this.errorMessage = 'The server did not return the session identifier.';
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
          this.showToast(`Resuming exercise in progress #${activeSid}...`);
          this.loadScenarioStep(activeSid);
        } else {
          this.errorMessage = msg || 'Unable to start the exercise.';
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
        this.showToast(err?.error?.message || 'Duel unavailable at the moment.');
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
      case 'DAILY': return 'Daily Challenge';
      case 'WEEKLY': return 'Weekly Mission';
      case 'DUEL': return 'Compare my score';
      case 'THEMATIC': return 'Thematic';
      default: return 'Competition';
    }
  }

  getChallengeScenarioTitle(code?: string): string {
    if (!code) return 'Trading Floor Scenario';
    const found = this.scenariosList.find(s => s.code === code) || this.exercisesList.find(e => e.code === code);
    return found?.title || code.replace(/_/g, ' ');
  }

  playChallenge(challenge: WeeklyChallenge): void {
    this.selectedChallengeDetail = null;
    this.activeChallengeContext = challenge;
    this.showToast(`Ranked challenge: ${challenge.title} (+${challenge.completionBonusXp || challenge.firstPlaceBonusXp} XP at stake)`);
    this.setTab('simulator');
    this.startScenario(challenge.targetScenarioCode);
  }

  practiceChallengeInTeam(challenge: WeeklyChallenge, mode: RoomMode): void {
    this.selectedChallengeDetail = null;
    this.activeChallengeContext = null;
    this.showToast(
      mode === 'SQUAD'
        ? `Free Squad 4P practice on "${this.getChallengeScenarioTitle(challenge.targetScenarioCode)}" (outside the Solo ranking).`
        : `Free Duo 2P practice on "${this.getChallengeScenarioTitle(challenge.targetScenarioCode)}" (outside the Solo ranking).`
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
    if (!seconds || seconds <= 0) return 'Closed';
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
      FIRST_COURSE_COMPLETED: { iconType: 'course', title: 'First Course Completed', desc: 'Successfully completed the first theory course', category: 'achievement' },
      PERFECT_QUIZ: { iconType: 'quiz', title: 'Perfect Quiz Score', desc: 'Academic excellence: 100% on an assessment', category: 'achievement' },
      DISCIPLINED_TRADER: { iconType: 'target', title: 'Disciplined Trader', desc: 'Strict adherence to the trading plan and execution rules', category: 'skill' },
      PORTFOLIO_MASTER: { iconType: 'portfolio', title: 'Portfolio Manager', desc: 'Mastery of diversification and asset allocation', category: 'skill' },
      RISK_GUARDIAN: { iconType: 'shield', title: 'Risk Guardian', desc: 'Strict capital protection and systematic Stop-Loss', category: 'risk' },
      PATH_GRADUATE: { iconType: 'graduate', title: 'Curriculum Graduate', desc: 'Official completion of an entire academic path', category: 'elite' },
      XP_CENTURION: { iconType: 'xp', title: 'XP Centurion', desc: 'Passed the 100 market experience points mark', category: 'achievement' },
      XP_MASTER: { iconType: 'xp', title: 'XP Session Master', desc: 'Reached the 500 XP tier with distinction', category: 'elite' },
      MARKET_DETECTIVE: { iconType: 'analyst', title: 'Chartist Analyst', desc: 'Accurate detection of chart patterns and breakouts', category: 'skill' },
      VOLATILITY_SURVIVOR: { iconType: 'chart', title: 'Volatility Survivor', desc: 'Held the position without exceeding the maximum drawdown', category: 'risk' },
      DUEL_CHAMPION: { iconType: 'trophy', title: 'Challenge Champion', desc: 'Won a competitive session on the simulator', category: 'elite' },
      CONSISTENT_IMPROVER: { iconType: 'chart', title: 'Steady Progress', desc: 'Consistent improvement of the win/loss ratio', category: 'skill' },
      STREAK_3_DAYS: { iconType: 'streak', title: '3-Day Discipline', desc: '3 consecutive market sessions completed', category: 'achievement' },
      STREAK_7_DAYS: { iconType: 'streak', title: '7-Day Discipline', desc: '7 consecutive market sessions completed', category: 'elite' },

      // Alias et défis
      FIRST_LESSON: { iconType: 'course', title: 'First Lesson', desc: 'First lesson mastered', category: 'achievement' },
      QUIZ_MASTER: { iconType: 'quiz', title: 'Quiz Master', desc: 'Repeated excellence on timed assessments', category: 'achievement' },
      MARKET_ANALYST: { iconType: 'analyst', title: 'Market Analyst', desc: 'Multi-step simulations completed successfully', category: 'skill' },
      PORTFOLIO_ARCHITECT: { iconType: 'portfolio', title: 'Portfolio Architect', desc: 'Allocation and R:R calculations validated', category: 'skill' },
      CHALLENGE_STREAK_3: { iconType: 'streak', title: '3-Day Streak', desc: '3 consecutive challenges completed', category: 'achievement' },
      CHALLENGE_STREAK_7: { iconType: 'streak', title: '7-Day Streak', desc: '7 consecutive challenges completed', category: 'elite' },
      CHALLENGE_RISK_MASTER: { iconType: 'shield', title: 'Risk Master', desc: 'Challenge completed with an exemplary risk ratio', category: 'risk' },
      CHALLENGE_DUEL_WINNER: { iconType: 'trophy', title: 'Duel Winner', desc: 'Won a 1v1 market duel', category: 'elite' },
      CHALLENGE_ALL_ROUNDER: { iconType: 'trophy', title: 'Market All-Rounder', desc: 'Active participation in several challenge categories', category: 'elite' }
    };

    if (map[code]) return map[code];

    const cleanTitle = code
      .toLowerCase()
      .split('_')
      .map(w => w.charAt(0).toUpperCase() + w.slice(1))
      .join(' ');

    return { iconType: 'default', title: cleanTitle, desc: 'Official TradeX Academy accreditation', category: 'achievement' };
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
        return { title: 'DCA (Dollar Cost Averaging)', text: 'Scheduled investment of a fixed amount every month: buys more units when prices fall and smooths the entry cost.' };
      case 'LUMP':
        return { title: 'Lump-Sum Purchase', text: 'Commits all capital from the first month: captures rising markets faster but takes the full hit of an early correction.' };
      case 'PRU':
        return { title: 'ACP (Average Cost Price)', text: 'Weighted average acquisition cost of your securities: above this level, your cumulative position is in profit.' };
      case 'DD':
        return { title: 'Maximum Drawdown', text: 'The largest decline measured between a portfolio peak and the following trough before recovery.' };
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
          ? 'Server unreachable while loading the history.'
          : (err?.error?.message || 'Unable to load your quiz history.');
      }
    });
  }

  // ==========================================
  // VÉRIFICATION PUBLIQUE & IMPRESSION CERTIFICAT
  // ==========================================
  verifyCertificateCode(): void {
    const code = this.verifyCodeInput.trim();
    if (!code) {
      this.verificationMessage = 'Please enter a certificate code.';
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
          this.verificationMessage = res.data.valid ? 'Authentic certificate, validated by TradeX Academy!' : 'Certificate not found or invalid.';
        } else {
          this.verificationMessage = 'Certificate not found.';
        }
      },
      error: err => {
        this.verifyingCertificate = false;
        this.verificationMessage = err.error?.message || 'Certificate not recognised or not found.';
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
    if (t.includes('stop') || t.includes('risque') || t.includes('risk')) return 'STOP_LOSS';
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
      situation: `Lesson: ${this.selectedLesson?.title || ''} (${this.selectedLesson?.courseTitle || ''})`,
      userQuestion: q
    }).subscribe({
      next: (resp: any) => {
        this.coachLoading = false;
        const msg = resp?.data?.display_text || resp?.data?.spoken_response || "Here is the explanation for this concept.";
        this.lessonCoachMessage = msg;
        if (this.voiceIsSpeaking) {
          this.voiceCopilotService.stopSpeaking();
          this.voiceCopilotService.speak(msg);
        }
      },
      error: () => {
        this.coachLoading = false;
        this.lessonCoachMessage = 'Analyse the chart carefully and apply strict risk management.';
      }
    });
  }

  toggleLessonCoachVoice(): void {
    if (this.voiceIsSpeaking) {
      this.voiceCopilotService.stopSpeaking();
      this.voiceIsSpeaking = false;
      return;
    }
    const txt = this.lessonCoachMessage || `Welcome to the lesson ${this.selectedLesson?.title || ''}. Look at the mission and ask me your questions.`;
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
      this.recommendationsError = 'The recommended scenario is no longer available.';
    }
  }

  startRecommendedQuiz(rec: RecommendationItem): void {
    if (!Number.isInteger(rec.targetId) || rec.targetId! <= 0) return;
    this.learningService.getCourseDetail(rec.targetId!).pipe(takeUntil(this.destroy$)).subscribe({
      next: result => {
        const quizId = result.success ? result.data?.quizId : undefined;
        if (quizId && quizId > 0) this.startQuiz(quizId);
        else this.recommendationsError = 'No quiz available for this recommended course.';
      },
      error: () => this.recommendationsError = 'The recommended course is no longer available.'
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
          this.skillsError = res.message || 'Skills are temporarily unavailable.';
        }
      },
      error: err => {
        this.skillsList = [];
        this.skillsError = err?.error?.message || 'Skills are temporarily unavailable.';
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
        this.recommendationsError = 'Recommendations are temporarily unavailable.';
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
            .trim() || 'Analysis generated.';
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
            text: 'Sorry, a temporary issue occurred. Please rephrase your question.',
            time: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
          });
          this.scrollMentorChatToBottom();
        }
      },
      error: () => {
        this.mentorLoading = false;
        this.mentorMessages.push({
          sender: 'mentor',
          text: 'The AI mentoring service is temporarily unavailable.',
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
        text: 'New session started. Ask a question about your profile or your charts, or request a calculation (Position Sizing, R:R Ratio).',
        time: 'Maintenant'
      }
    ];
    this.mentorFollowUps = [
      'Give me a full review of my profile and my scores',
      'Calculate my position size with €10000, 1.5% risk, entry 120, stop 114',
      'Explain the order book, the spread and slippage'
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
      this.rrErrorMessage = 'Enter positive values. For a LONG, the stop must be below the entry and the target above it; the reverse for a SHORT.';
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
        formula: 'Total Risk = €50,000 × 1.5% = €750\nRisk per share = €120 - €114 = €6\nSize = €750 / €6 = 125 shares',
        expl: 'Perfect! By buying exactly 125 NVIDIA shares, your maximum loss if the stop-loss at €114 is triggered will be 125 × €6 = €750, exactly your allocated 1.5% of capital.'
      },
      'RISK_REWARD_01': {
        expected: 3,
        tolerance: 0.1,
        xp: 25,
        formula: 'Risk (R) = 1.0820 - 1.0780 = 40 pips (0.0040)\nExpected Gain = 1.0940 - 1.0820 = 120 pips (0.0120)\nR:R Ratio = 120 / 40 = 3 (or 1:3)',
        expl: 'Excellent! Your 3:1 ratio means you are targeting 3 times your initial risk. With this ratio, a win rate of just 33% is enough to be profitable in the long run.'
      },
      'ORDER_BOOK_VWAP_01': {
        expected: 100.50,
        tolerance: 0.05,
        xp: 45,
        formula: 'Total Paid = (500 × €100) + (500 × €100.50) + (500 × €101) = 50,000 + 50,250 + 50,500 = €150,750\nVWAP = €150,750 / 1,500 shares = €100.50',
        expl: 'Brilliant! The volume-weighted average price (VWAP) is €100.50. You can see the effect of slippage: your order consumed several levels of the sell side of the book, raising the average execution cost.'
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
          ex.feedbackMessage = res.data.feedback || `✓ Correct answer! Calculation validated (+${localCheck?.xp || 35} XP).`;
          ex.explanation = res.data.explanation || (localCheck ? `${localCheck.expl}\n\n[Calculation Breakdown and Formula]\n${localCheck.formula}` : '');
          this.showToast(res.data.xpAwarded > 0 ? `Exercise completed: +${res.data.xpAwarded} XP.` : 'Exercise already completed.');
          this.loadUserProgressAndBadges();
        } else {
          ex.xpAwarded = 0;
          ex.feedbackMessage = localCheck
            ? `❌ Your answer (${answer} ${ex.unit}) is not quite right. The expected answer is: ${localCheck.expected} ${ex.unit}.`
            : (res.data.feedback || 'Incorrect answer — have another go.');
          ex.explanation = localCheck
            ? `💡 Understanding the calculation method:\n\n${localCheck.formula}\n\n${localCheck.expl}`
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
      ex.feedbackMessage = `✓ Correct answer! Calculation validated (+${check.xp} XP).`;
      ex.explanation = `${check.expl}\n\n[Calculation Breakdown and Formula]\n${check.formula}`;
      this.showToast(`Practical exercise completed: +${check.xp} XP!`);
    } else {
      ex.xpAwarded = 0;
      ex.feedbackMessage = `❌ Your answer (${answer} ${ex.unit}) is not quite right. The expected answer is: ${check.expected} ${ex.unit}.`;
      ex.explanation = `💡 Understanding the calculation method:\n\n${check.formula}\n\n${check.expl}`;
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
            exercise.feedbackMessage = 'Exercise already completed.';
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
