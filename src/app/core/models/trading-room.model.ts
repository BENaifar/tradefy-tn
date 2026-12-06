export type RoomStatus = 'WAITING' | 'READY' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';
export type RoomMode = 'DUO' | 'SQUAD';
export type CoopLobbyMode = 'DUO' | 'SQUAD' | 'DUEL';
export type DuelStatus = 'WAITING_TEAMS' | 'READY' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';
export type PlayerRole = 'TRADER' | 'RISK_MANAGER' | 'ANALYST' | 'STRATEGIST';
export type CoopEventType =
  | 'ROOM_CREATED'
  | 'ROOM_JOINED'
  | 'ROOM_UPDATED'
  | 'PLAYER_JOINED'
  | 'PLAYER_LEFT'
  | 'PLAYER_CONNECTED'
  | 'PLAYER_DISCONNECTED'
  | 'PLAYER_READY'
  | 'GAME_STARTED'
  | 'FLOOR_ANALYST_BRIEF'
  | 'FLOOR_STRATEGIST_PLAN'
  | 'DECISION_PROPOSED'
  | 'DECISION_ENDORSED'
  | 'DECISION_APPROVED'
  | 'DECISION_REJECTED'
  | 'DECISION_EXECUTED'
  | 'MARKET_TICK'
  | 'PROPOSAL_EXPIRED'
  | 'POSITION_OPENED'
  | 'POSITION_UPDATED'
  | 'POSITION_CLOSED'
  | 'SCENARIO_UPDATED'
  | 'GAME_COMPLETED'
  | 'GAME_CANCELLED';

export interface CoopPlayerDto {
  seatIndex?: number;
  userId: number;
  pseudo: string;
  role: PlayerRole;
  ready: boolean;
  connected: boolean;
}

export interface AnalystBriefDto {
  authorUserId: number;
  authorPseudo: string;
  marketSignal: string;
  recommendedBias: string;
  note: string;
  updatedAt: string;
}

export interface StrategistPlanDto {
  authorUserId: number;
  authorPseudo: string;
  maxExposurePercent: number;
  stopLossRequired: boolean;
  strategyNote: string;
  updatedAt: string;
}

export interface OpenRoomSummaryDto {
  roomId: string;
  inviteCode: string;
  roomMode: RoomMode;
  hostPseudo: string;
  scenarioCode: string;
  missionName: string;
  asset: string;
  initialCapital: number;
  currentPlayers: number;
  maxPlayers: number;
  nextAssignedRole: string;
  createdAt: string;
}

export interface CoopChoiceOption {
  choiceId: string;
  label: string;
  action: 'BUY_PERCENT' | 'SHORT_PERCENT' | 'SELL_ALL' | 'HOLD';
  capitalPercent: number;
  stopLoss: boolean;
}

export interface CoopPendingDecision {
  proposedByUserId: number;
  proposedByPseudo: string;
  choiceId: string;
  label: string;
  action: string;
  capitalPercent: number;
  stopLoss: boolean;
  freeStrategy?: boolean;
  referencePrice?: number;
  stopLossPrice?: number | null;
  takeProfitPrice?: number | null;
  exposedCapitalEur?: number;
  positionUnits?: number;
  unitLabel?: string;
  potentialLossEur?: number | null;
  potentialGainEur?: number | null;
  riskPercentOfCapital?: number | null;
  riskRewardRatio?: number | null;
  currencyNote?: string;
  riskViolations?: string[];
  rationale: string;
  status: 'PROPOSED' | 'APPROVED' | 'REJECTED';
  rejectionReason?: string;
  strategistStatus?: 'PENDING' | 'ENDORSED' | 'CONCERN' | string;
  strategistPseudo?: string;
  strategistComment?: string;
  referenceTickIndex?: number;
  proposedAt: string;
}

export interface CoopActivePosition {
  positionId: string;
  stepIndex: number;
  label: string;
  action: 'BUY_PERCENT' | 'SHORT_PERCENT' | string;
  capitalPercent: number;
  exposedCapitalEur: number;
  positionUnits: number;
  unitLabel: string;
  entryPrice: number;
  entryTickIndex: number;
  stopLossPrice?: number | null;
  takeProfitPrice?: number | null;
  currentPrice: number;
  unrealizedPnlEur: number;
  exitPrice?: number | null;
  realizedPnlEur?: number | null;
  status: 'OPEN' | 'CLOSED_SL' | 'CLOSED_TP' | 'CLOSED_MANUAL' | 'CLOSED_STEP_END' | string;
  closeReason?: string;
  gapSlippageEur?: number;
  riskPercentOfCapital?: number | null;
  riskRewardRatio?: number | null;
  riskViolations?: string[];
  openedAt: string;
  closedAt?: string | null;
}

export interface ProposeFreeStrategyPayload {
  choiceId?: string;
  action?: 'BUY_PERCENT' | 'SHORT_PERCENT' | 'HOLD' | 'SELL_ALL';
  capitalPercent?: number;
  stopLossPrice?: number | null;
  takeProfitPrice?: number | null;
  rationale: string;
}

export interface CoopWhatHappened {
  decisionSummary: string;
  effectSummary: string;
  issueIdentified: string;
  whatToWatch: string;
}

export interface CoopDecisionFeedback {
  decisionId: string;
  stepIndex: number;
  choiceId: string;
  choiceLabel: string;
  action: string;
  capitalPercent: number;
  stopLoss: boolean;
  capitalBefore: number;
  currentBalance: number;
  priceBefore: number;
  executedPrice: number;
  recentPrices: number[];
  stepSituation: string;
  traderPseudo: string;
  traderRationale: string;
  riskManagerPseudo: string;
  riskManagerComment: string;
  stepPnl: number;
  ruleMet: boolean;
  evaluatedRule: string;
  verdictMessage: string;
  explanation: string;
  coachExplanation: string;
  whatHappened?: CoopWhatHappened;
  learnedConcept: string;
  learnedConceptDetail: string;
  riskScoreAtDecision: number;
}

export interface CoopDecisionHistoryItem {
  decisionId: string;
  stepIndex: number;
  choiceId: string;
  label: string;
  action: string;
  traderRationale: string;
  riskManagerDecision: string;
  executedPrice: number;
  stepPnl: number;
  ruleMet: boolean;
  explanation: string;
  replaySnapshot?: CoopDecisionFeedback;
}

export interface CoopScoringSummary {
  finalScore: number;
  disciplineScore: number;
  riskManagementScore: number;
  pnlScore: number;
  profitLoss: number;
  returnPercent: number;
  maxDrawdownPercent: number;
  passed: boolean;
  scoringFormula: string;
  penaltiesApplied: string[];
  whatWentWell: string[];
  mistakesMade: string[];
  whyExplanation: string;
  howToImprove: string[];
}

export interface CoopChatMessage {
  senderUserId?: number | null;
  senderPseudo: string;
  content: string;
  sentAt: string;
  systemMessage: boolean;
}

export interface CoopRoomState {
  eventType: CoopEventType;
  roomId: string;
  inviteCode: string;
  roomMode?: RoomMode;
  duelId?: string | null;
  duelTeam?: 'A' | 'B' | null;
  maxPlayers?: number;
  connectedCount?: number;
  status: RoomStatus;
  scenarioCode: string;
  missionName: string;
  asset: string;
  seed: number;
  initialCapital: number;
  teamCapital: number;
  currentStep: number;
  totalSteps: number;
  liveTickIndex?: number;
  stepTickCount?: number;
  maxTicksPerStep?: number;
  currentPrice: number;
  recentPrices: number[];
  currentStepSituation: string;
  currentDrawdownPercent: number;
  availableChoices: CoopChoiceOption[];
  player1?: CoopPlayerDto;
  player2?: CoopPlayerDto;
  player3?: CoopPlayerDto;
  player4?: CoopPlayerDto;
  players?: CoopPlayerDto[];
  analystBrief?: AnalystBriefDto | null;
  strategistPlan?: StrategistPlanDto | null;
  pendingDecision?: CoopPendingDecision | null;
  activePosition?: CoopActivePosition | null;
  lastDecisionFeedback?: CoopDecisionFeedback | null;
  decisionHistory: CoopDecisionHistoryItem[];
  scoringSummary?: CoopScoringSummary | null;
  recentChat: CoopChatMessage[];
  timestamp: string;
}

export type InvitationStatus = 'INVITED' | 'ACCEPTED' | 'DECLINED' | 'EXPIRED' | 'CANCELLED';

export interface MatchInvitationDto {
  invitationId: string;
  fromUserId: number;
  fromPseudo: string;
  toUserId: number;
  toPseudo: string;
  scenarioCode: string;
  missionName: string;
  status: InvitationStatus;
  createdAt: string;
  expiresAt: string;
  remainingSeconds: number;
}

export interface MatchmakingStateDto {
  available: boolean;
  availableCount: number;
  outgoingInvitation?: MatchInvitationDto | null;
  incomingInvitation?: MatchInvitationDto | null;
}

export interface MatchmakingWsEventDto {
  eventType:
    | 'MATCH_INVITATION_RECEIVED'
    | 'MATCH_INVITATION_SENT'
    | 'MATCH_ACCEPTED'
    | 'MATCH_DECLINED'
    | 'MATCH_EXPIRED'
    | 'MATCH_CANCELLED';
  message: string;
  invitation?: MatchInvitationDto;
  roomState?: CoopRoomState;
}

export interface OpenDuelSummaryDto {
  duelId: string;
  inviteCode: string;
  scenarioCode: string;
  missionName: string;
  asset: string;
  hostPseudo: string;
  teamACount: number;
  teamBCount: number;
  totalPlayers: number;
  maxPlayers: number;
  status: DuelStatus | string;
  createdAt: string;
}

export interface DuelFinalStepSummaryDto {
  stepIndex: number;
  action: string;
  stepPnl: number;
  ruleMet: boolean;
  outcomeLabel: string;
}

export interface DuelTeamPublicDto {
  teamCode: 'A' | 'B' | string;
  teamLabel: string;
  players: CoopPlayerDto[];
  readyCount: number;
  maxPlayers: number;
  roomStatus: RoomStatus | string;
  currentStep: number;
  totalSteps: number;
  teamCapital: number;
  currentDrawdownPercent: number;
  hasOpenPosition: boolean;
  completedDecisionsCount: number;
  baseScore?: number | null;
  duelAdjustedScore?: number | null;
  passivityPenalty?: number | null;
  disciplineScore?: number | null;
  riskManagementScore?: number | null;
  pnlScore?: number | null;
  profitLoss?: number | null;
  finalStepSummaries?: DuelFinalStepSummaryDto[] | null;
}

export interface CoopDuelStateDto {
  eventType: string;
  duelId: string;
  inviteCode: string;
  status: DuelStatus;
  scenarioCode: string;
  missionName: string;
  asset: string;
  sharedSeed: number;
  initialCapital: number;
  duelTickIndex: number;
  currentPrice: number;
  recentPrices: number[];
  myTeam?: 'A' | 'B' | null;
  myRoomId?: string | null;
  teamA: DuelTeamPublicDto;
  teamB: DuelTeamPublicDto;
  winnerTeam?: 'TEAM_A' | 'TEAM_B' | 'DRAW' | null;
  finishReason?: string | null;
  forfeitedByTeam?: string | null;
  rankingSummary?: string | null;
  ephemeralRankingNotice?: string | null;
  startedAt?: string | null;
  completedAt?: string | null;
  timestamp: string;
}
