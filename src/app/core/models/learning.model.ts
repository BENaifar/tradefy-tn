export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
}

export type DifficultyLevel = 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED' | 'EXPERT';
export type PublishStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED';
export type SkillCategory = 
  | 'MARKET_BASICS' 
  | 'TECHNICAL_ANALYSIS' 
  | 'RISK_MANAGEMENT' 
  | 'PORTFOLIO_MANAGEMENT' 
  | 'MACRO_ECONOMICS' 
  | 'CRYPTO_ASSETS';

export type QuestionType = 'SINGLE_CHOICE' | 'MULTIPLE_CHOICE' | 'TRUE_FALSE' | 'CASE_STUDY';
export type AnswerChoice = 'A' | 'B' | 'C' | 'D' | 'OPTION_A' | 'OPTION_B' | 'OPTION_C' | 'OPTION_D';
export type QuizAttemptStatus = 'IN_PROGRESS' | 'PASSED' | 'FAILED' | 'EXPIRED';
export type ScenarioSessionStatus = 'IN_PROGRESS' | 'COMPLETED' | 'ABANDONED' | 'LIQUIDATED';
export type SkillLevel = 'WEAK' | 'AVERAGE' | 'MASTERED';

// ==========================================
// 1. PATHS, COURSES & LESSONS
// ==========================================
export interface LearningPath {
  id: number;
  title: string;
  description: string;
  level: DifficultyLevel;
  status: PublishStatus;
  isPublished?: boolean;
  targetAudience?: string;
  courseCount?: number;
  isEnrolled?: boolean;
  enrolled?: boolean;
  userProgress?: number;
  lessonsCompletedPercent?: number;
  quizzesPassed?: number;
  totalQuizzes?: number;
  scenariosPassed?: number;
  totalScenarios?: number;
  completed?: boolean;
  certified?: boolean;
  courses?: CourseSummary[];
}

export interface CourseSummary {
  id: number;
  code?: string;
  title: string;
  description: string;
  difficulty: DifficultyLevel;
  duration: number;
  position: number;
  status: PublishStatus;
  skillCategory: SkillCategory;
  isPublished?: boolean;
  orderIndex?: number;
  estimatedMinutes?: number;
  isLocked?: boolean;
  isUnlocked?: boolean;
  unlocked?: boolean;
  isCompleted?: boolean;
  completed?: boolean;
  lessonsCompleted?: number;
  totalLessons?: number;
  lessonCount?: number;
  quizPassed?: boolean;
  scenarioCompleted?: boolean;
}

export interface CourseDetail extends CourseSummary {
  pathId: number;
  pathTitle: string;
  lessons: LessonSummary[];
  quizId?: number;
  quiz?: QuizSummary;
}

export interface LessonSummary {
  id: number;
  title: string;
  position: number;
  isCompleted?: boolean;
  completed?: boolean;
}

export interface LessonDetail {
  id: number;
  title: string;
  content: string;
  contentSummary?: string;
  videoUrl?: string;
  resourceUrl?: string;
  position: number;
  courseId: number;
  courseTitle: string;
  pathId?: number;
  isCompleted: boolean;
  completed?: boolean;
}

// ==========================================
// 2. RESUME & MISTAKES
// ==========================================
export interface ResumeResponse {
  status?: string;
  hasActiveLearning?: boolean;
  pathId?: number;
  pathTitle?: string;
  path?: string;
  courseId?: number;
  courseTitle?: string;
  course?: string;
  activityType?: 'LESSON' | 'QUIZ' | 'SCENARIO' | 'NONE';
  activityId?: number;
  activityCode?: string;
  activityTitle?: string;
  title?: string;
  actionUrl?: string;
  route?: string;
  link?: string;
  position?: number;
  estimatedDurationMinutes?: number;
  lessonId?: number;
  lessonTitle?: string;
  nextActionType?: 'ENROLL' | 'CONTINUE_LESSON' | 'TAKE_QUIZ' | 'PLAY_SCENARIO' | 'VIEW_CERTIFICATE' | 'NONE';
  nextActionMessage?: string;
  overallProgressPercent?: number;
}

export interface MistakeQuestionItem {
  questionId: number;
  attemptId?: number;
  quizId?: number;
  text?: string;
  questionContent?: string;
  explanation: string;
  skillCategory?: SkillCategory | string;
  difficulty?: DifficultyLevel;
  yourAnswer?: string;
  yourAnswerText?: string;
  yourWrongChoice?: AnswerChoice | string;
  correctAnswer?: string;
  correctAnswerText?: string;
  correctChoice?: AnswerChoice | string;
  optionA?: string;
  optionB?: string;
  optionC?: string;
  optionD?: string;
  options?: { [key in AnswerChoice]?: string };
  quizTitle?: string;
  courseTitle?: string;
  attemptDate?: string;
  failedAt?: string;
}

export interface PagedMistakesResponse {
  content: MistakeQuestionItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last?: boolean;
}

// ==========================================
// 3. QUIZ & EVALUATIONS
// ==========================================
export interface QuizSummary {
  id: number;
  title: string;
  duration: number;
  passingScore: number;
  questionCount: number;
}

export interface StartQuizResponse {
  attemptId: number;
  quizId: number;
  quizTitle: string;
  durationMinutes: number;
  expiresAt: string;
  passingScore: number;
  questions: QuizQuestionItem[];
}

export interface QuizQuestionItem {
  id: number;
  content: string;
  type: QuestionType;
  difficulty: DifficultyLevel;
  skillCategory: SkillCategory;
  optionA: string;
  optionB: string;
  optionC?: string;
  optionD?: string;
}

export interface SubmitQuizAnswer {
  questionId: number;
  selectedOption: AnswerChoice | null;
}

export interface QuizCorrectionItem {
  questionId: number;
  questionContent?: string;
  explanation?: string;
  selectedOption?: string;
  correctOption?: string;
  isCorrect?: boolean;
  correct?: boolean;
  optionA?: string;
  optionB?: string;
  optionC?: string;
  optionD?: string;
}

export interface QuizResultResponse {
  attemptId: number;
  quizId: number;
  quizTitle?: string;
  courseId?: number;
  courseTitle?: string;
  attemptNumber?: number;
  startedAt?: string;
  completedAt?: string;
  score: number;
  passingScore: number;
  passed: boolean;
  status: QuizAttemptStatus;
  correctAnswersCount?: number;
  totalQuestionsCount?: number;
  xpEarned: number;
  nextUnlockedCourseId?: number;
  corrections?: QuizCorrectionItem[];
}

// ==========================================
// 4. MARKET SIMULATION SCENARIOS
// ==========================================
export interface MarketScenario {
  code: string;
  title: string;
  description: string;
  initialCapital: number;
  difficulty: DifficultyLevel;
  durationMinutes: number;
  skillCategory: SkillCategory;
  primaryAsset: string;
  basePrice: number;
  stepsCount: number;
  simulatedData?: boolean;
  pathCode?: string;
  courseCode?: string;
  courseId?: number;
  targetCourseTitle?: string;
  userStatus?: string;
  bestScore?: number;
  unlocked?: boolean;
  lockReason?: string | null;
}

export interface StartScenarioResponse {
  id?: number;
  sessionId?: number;
  scenarioCode: string;
  scenarioTitle: string;
  initialBalance: number;
  currentBalance: number;
  currentStep: number;
  totalSteps: number;
  status: ScenarioSessionStatus;
}

export interface ScenarioStepResponse {
  sessionId: number;
  stepIndex: number;
  totalSteps: number;
  situation: string;
  primaryAsset: string;
  currentPrice: number;
  currentBalance: number;
  initialBalance: number;
  currentDrawdownPercent?: number;
  scenarioTitle?: string;
  choices: ScenarioChoice[];
}

export interface PracticalExerciseResult {
  exerciseCode: string;
  correct: boolean;
  alreadyCompleted: boolean;
  xpAwarded: number;
  totalXp: number;
  feedback: string;
  explanation?: string;
}

export interface PracticalExerciseStatus {
  exerciseCode: string;
  completed: boolean;
  xpAwarded: number;
}

export interface ScenarioChoice {
  id?: string;
  choiceId?: string;
  label: string;
  action: 'BUY_PERCENT' | 'SHORT_PERCENT' | 'SELL_ALL' | 'HOLD' | 'HEDGE';
  capitalPercent: number;
  stopLoss: boolean;
}

export interface ScenarioDecisionResult {
  sessionId: number;
  stepIndex: number;
  choiceId: string;
  ruleMet: boolean;
  executedPrice?: number;
  resultPnl?: number;
  feedbackMessage?: string;
  evaluatedRule?: string;
  lessonId?: number;
  currentBalance: number;
  isLastStep: boolean;
  lastStep?: boolean;
  nextStepIndex?: number;
  currentDrawdownPercent?: number;
  riskScoreAtDecision?: number;
  liquidated?: boolean;
}

export interface ScenarioCompletionResponse {
  id?: number;
  sessionId?: number;
  scenarioCode: string;
  scenarioTitle?: string;
  finalScore: number;
  disciplineScore?: number;
  riskManagementScore?: number;
  pnlScore?: number;
  maxDrawdownPercent?: number;
  scoringFormula?: string;
  penaltiesApplied?: string[];
  whatWentWell?: string[];
  mistakesMade?: string[];
  whyExplanation?: string;
  howToImprove?: string[];
  passed: boolean;
  initialBalance: number;
  finalBalance: number;
  profitLoss: number;
  returnPercent: number;
  riskScore?: number;
  xpEarned: number;
  bestPreviousScore?: number;
  deltaScore?: number;
  isImprovement?: boolean;
  improvement?: boolean;
  feedback: string;
  feedbacks?: {
    code: string;
    severity: string;
    message: string;
    evidence?: string;
    lessonId?: number;
  }[];
}

// ==========================================
// 5. SKILLS RADAR & RECOMMENDATIONS
// ==========================================
export interface SkillMasteryItem {
  category: SkillCategory;
  categoryLabel?: string;
  mastery: number; // 0 to 100
  level: SkillLevel;
  dataPoints: number;
  trend?: 'IMPROVING' | 'STABLE' | 'DECLINING' | string;
  improvement?: {
    firstScore: number;
    latestScore: number;
    delta: number;
    series: number[];
  };
}

export interface RecommendationFactor {
  name: string;
  value: number;
  threshold: number;
  impact: 'HIGH' | 'MEDIUM' | 'LOW' | string;
}

export interface RecommendationItem {
  type?: string;
  recommendationType?: string;
  targetType?: string;
  ruleCode?: string;
  priority: number;
  title: string;
  targetTitle: string;
  reason: string;
  factors?: RecommendationFactor[];
  expectedBenefit?: string;
  whatIf?: string;
  targetedSkill?: SkillCategory;
  currentMasteryScore?: number;
  actionType?: 'START_COURSE' | 'RETAKE_QUIZ' | 'PLAY_SCENARIO' | 'ADVANCED_SCENARIO';
  targetId?: number;
  targetCode?: string;
}

// ==========================================
// 6. CERTIFICATE, LEADERBOARD & CHALLENGES
// ==========================================
export interface CertificateResponse {
  certificateCode?: string;
  certificateHash?: string;
  learnerName?: string;
  learnerFullName?: string;
  learnerDisplayName?: string;
  pathTitle: string;
  averageScore?: number;
  overallScore?: number;
  completedAt?: string;
  issuedAt?: string;
  valid?: boolean;
  verified?: boolean;
}

export interface UserProgressData {
  userId: number;
  fullName: string;
  email: string;
  totalXP: number;
  currentLevel: number;
  completedCoursesCount: number;
  completedLessonsCount: number;
  passedQuizzesCount: number;
  completedScenariosCount: number;
  completedPathsCount: number;
  lessonsXP: number;
  quizzesXP: number;
  scenariosXP: number;
  practicalExercisesXP: number;
  pathsBonusXP: number;
  challengesBonusXP: number;
  earnedBadges: string[];
}

export interface UserChallengeStatus {
  challengeCode: string;
  challengeTitle: string;
  category?: string;
  themeBadge?: string;
  difficulty?: DifficultyLevel;
  objectiveSummary?: string;
  riskConstraintSummary?: string;
  targetScenarioCode: string;
  isoWeek: string;
  periodStart: string;
  periodEnd: string;
  periodEnded: boolean;
  secondsRemaining?: number;
  participated: boolean;
  passedTarget?: boolean;
  myBestScore?: number;
  bestDisciplineScore?: number;
  bestRiskScore?: number;
  bestMaxDrawdownPercent?: number;
  myRank?: number;
  totalParticipants: number;
  projectedBonusXp: number;
  earnedBonusXp: number;
}

export interface ChallengeLeaderboardEntry {
  rank: number;
  pseudo: string;
  bestScore: number;
  maxDrawdownPercent?: number;
  completedAt: string;
  isoWeek: string;
  podiumBonusXp: number;
  bonusAwarded: boolean;
  currentUser?: boolean;
  isCurrentUser?: boolean;
}

export interface ScenarioHistoryItem {
  id: number;
  scenarioCode: string;
  scenarioTitle: string;
  finalScore: number;
  passed: boolean;
  initialBalance: number;
  finalBalance: number;
  profitLoss: number;
  returnPercent: number;
  riskScore: number;
  xpEarned: number;
  completedAt: string;
  status: string;
}

export interface LeaderboardUser {
  rank: number;
  pseudo?: string;
  fullName: string;
  email?: string;
  currentLevel: number;
  totalXP: number;
  completedCourses?: number;
  completedCoursesCount?: number;
  badgesCount?: number;
}

export interface WeeklyChallenge {
  code: string;
  title: string;
  description: string;
  category?: 'DAILY' | 'WEEKLY' | 'DUEL' | 'THEMATIC' | string;
  themeBadge?: string;
  difficulty?: DifficultyLevel;
  objectiveSummary?: string;
  riskConstraintSummary?: string;
  targetScore?: number;
  maxRiskAllowed?: number;
  active?: boolean;
  targetScenarioCode: string;
  targetScenarioTitle: string;
  isoWeek: string;
  periodStart: string;
  periodEnd: string;
  periodEnded: boolean;
  secondsRemaining?: number;
  participantsCount: number;
  completionBonusXp?: number;
  firstPlaceBonusXp: number;
  secondPlaceBonusXp: number;
  thirdPlaceBonusXp: number;
}

export interface ChallengeHistoryEntry {
  sessionId: number;
  challengeCode: string;
  challengeTitle: string;
  category: string;
  scenarioCode: string;
  finalScore: number;
  disciplineScore: number;
  riskManagementScore: number;
  pnlScore: number;
  maxDrawdownPercent: number;
  profitLoss: number;
  passed: boolean;
  completedAt: string;
}

export interface DuelParticipantMetrics {
  pseudo: string;
  realOpponent: boolean;
  finalScore: number;
  disciplineScore: number;
  riskManagementScore: number;
  pnlScore: number;
  maxDrawdownPercent: number;
  profitLoss: number;
  completedAt?: string;
}

export interface ChallengeDuelComparison {
  challengeCode: string;
  challengeTitle: string;
  scenarioCode: string;
  userParticipated: boolean;
  player?: DuelParticipantMetrics;
  opponent: DuelParticipantMetrics;
  winner: 'PLAYER' | 'OPPONENT' | 'DRAW' | 'PENDING' | string;
  summaryMessage: string;
}

export interface UserChallengeSummary {
  currentDailyStreak: number;
  bestDailyStreak: number;
  totalChallengesCompleted: number;
  distinctChallengesCompleted: number;
  totalEngagementBonusXp: number;
  totalPodiumBonusXp: number;
  unlockedMilestones: string[];
  recentHistory: ChallengeHistoryEntry[];
}

// ==========================================
// 7. ADMIN STATS & MANAGEMENT
// ==========================================
export interface AdminLearningStats {
  learners: {
    totalEnrolled: number;
    activeLast7Days: number;
    newLast7Days: number;
  };
  paths: {
    pathId: number;
    title: string;
    enrolled: number;
    completionRate: number;
    certifiedCount: number;
  }[];
  courses: {
    courseId: number;
    title: string;
    averageLessonProgress: number;
    quizPassRate: number;
  }[];
  quizzes: {
    byQuiz: {
      quizId: number;
      title: string;
      attempts: number;
      passRate: number;
      averageScore: number;
      averageAttemptsPerUser: number;
    }[];
    mostMissedQuestions: {
      questionId: number;
      texte?: string;
      text?: string;
      missRate: number;
      skillCategory: SkillCategory;
    }[];
  };
  scenarios: {
    totalCompleted: number;
    totalAbandoned: number;
    byScenario: {
      code: string;
      completed: number;
      abandoned: number;
      passRate: number;
      averageScore: number;
    }[];
  };
  xp: {
    averageXpPerLearner: number;
    levelDistribution: { [key: number]: number };
  };
  totalCandidates?: number;
  activeCandidates?: number;
  totalPaths?: number;
  publishedPaths?: number;
  totalCourses?: number;
  totalLessons?: number;
  totalQuizzes?: number;
  totalQuestions?: number;
  totalQuizAttempts?: number;
  globalQuizPassRate?: number;
  globalAverageProgression?: number;
  totalCertifications?: number;
  totalChallengeParticipations?: number;
  challenges?: AdminChallengeOverview[];
  recentActivity?: AdminPlatformActivityItem[];
}

export interface AdminPlatformActivityItem {
  type: string;
  title: string;
  status: string;
  score?: number;
  timestamp: string;
}

export interface AdminChallengeOverview {
  code: string;
  title: string;
  description: string;
  category: string;
  themeBadge: string;
  difficulty: DifficultyLevel;
  objectiveSummary: string;
  riskConstraintSummary: string;
  targetScore: number;
  maxRiskAllowed: number;
  targetScenarioCode: string;
  active: boolean;
  completionBonusXp: number;
  firstPlaceBonusXp: number;
  secondPlaceBonusXp: number;
  thirdPlaceBonusXp: number;
  totalParticipants: number;
  totalSessions: number;
  passRate: number;
  averageScore: number;
}

export interface AdminChallengeParticipation {
  sessionId: number;
  userId: number;
  candidateName: string;
  email: string;
  finalScore: number;
  riskScore: number;
  profitLoss: number;
  status: string;
  startedAt: string;
  completedAt?: string;
}

export interface AdminCandidateSummary {
  userId: number;
  fullName: string;
  email: string;
  role: string;
  enabled: boolean;
  accountNonLocked: boolean;
  enrolledPathsCount: number;
  averageProgressionPercent: number;
  completedCoursesCount: number;
  completedLessonsCount: number;
  passedQuizzesCount: number;
  completedScenariosCount: number;
  certificationsCount: number;
  totalXp: number;
  currentLevel: number;
  lastActivityAt?: string;
}

export interface AdminCandidateDetail {
  userId: number;
  fullName: string;
  email: string;
  role: string;
  enabled: boolean;
  accountNonLocked: boolean;
  totalXp: number;
  currentLevel: number;
  lessonsXp: number;
  quizzesXp: number;
  scenariosXp: number;
  practicalExercisesXp: number;
  pathsBonusXp: number;
  challengesBonusXp: number;
  completedCoursesCount: number;
  completedLessonsCount: number;
  passedQuizzesCount: number;
  completedScenariosCount: number;
  certificationsCount: number;
  averageProgressionPercent: number;
  earnedBadges: string[];
  skillMasteryScores: { [key: string]: number };
  enrollments: {
    pathId: number;
    pathTitle: string;
    status: string;
    progressPercent: number;
    completedLessonsCount: number;
    totalLessonsCount: number;
    certified: boolean;
    enrolledAt: string;
    certifiedAt?: string;
  }[];
  quizAttempts: {
    attemptId: number;
    quizId: number;
    quizTitle: string;
    courseTitle: string;
    score: number;
    status: string;
    startedAt: string;
    completedAt?: string;
  }[];
  challengeSummary?: UserChallengeSummary;
  recentActivities: {
    type: string;
    userId: number;
    candidateName: string;
    title: string;
    status: string;
    score?: number;
    timestamp: string;
  }[];
}

export interface AdminPathDetailStats {
  pathId: number;
  title: string;
  enrolled: number;
  completionRate: number;
  certifiedCount: number;
  courses: AdminLearningStats['courses'];
  quizzes: AdminLearningStats['quizzes']['byQuiz'];
  scenarios: AdminLearningStats['scenarios']['byScenario'];
}

export interface MentorChatMessage {
  sender: 'user' | 'mentor';
  text: string;
  time: string;
  traderPersona?: string;
}

export interface MentorChatResponse {
  userMessage: string;
  mentorReply: string;
  traderPersona: string;
  timestamp: string;
}

