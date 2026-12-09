import { ChangeDetectorRef, Component, EventEmitter, Input, OnDestroy, OnInit, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Subject, takeUntil } from 'rxjs';
import { TradingRoomService } from '../../../../core/services/trading-room.service';
import { VoiceCopilotService } from '../../../../core/services/voice-copilot.service';
import { CoopSoundService } from '../../../../core/services/coop-sound.service';
import { TradingChartComponent } from '../../../../shared/components/trading-chart/trading-chart.component';
import { VisualActivityPrompt, VisualQuizActivityComponent } from '../visual-quiz-activity/visual-quiz-activity.component';
import { TradeDecisionReplayComponent } from '../trade-decision-replay/trade-decision-replay.component';
import { MiniLessonsInteractiveComponent, MiniLessonTopic } from '../mini-lessons-interactive/mini-lessons-interactive.component';
import {
  CoopChatMessage,
  CoopChoiceOption,
  CoopDecisionFeedback,
  CoopDuelStateDto,
  CoopPlayerDto,
  CoopRoomState,
  PlayerRole
} from '../../../../core/models/trading-room.model';

@Component({
  selector: 'app-trading-room-game',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    TradingChartComponent,
    VisualQuizActivityComponent,
    TradeDecisionReplayComponent,
    MiniLessonsInteractiveComponent
  ],
  templateUrl: './trading-room-game.component.html',
  styleUrls: ['./trading-room-game.component.scss']
})
export class TradingRoomGameComponent implements OnInit, OnDestroy {
  @Input() initialState!: CoopRoomState;
  @Input() duelState: CoopDuelStateDto | null = null;
  @Input() currentUserId: number | null = null;
  @Input() immersiveMode: boolean = true;
  @Output() backToArena = new EventEmitter<void>();
  @Output() replayRequested = new EventEmitter<void>();
  @Output() practiceScenarioRequested = new EventEmitter<string>();
  @Output() toggleImmersive = new EventEmitter<void>();

  private destroy$ = new Subject<void>();

  roomState!: CoopRoomState;
  chatMessages: CoopChatMessage[] = [];
  chatInput = '';
  selectedChoiceId = '';
  proposedRationale = '';
  rejectionReason = '';
  showRejectForm = false;
  loading = false;
  errorMsg = '';
  wsConnected = false;

  // Feedback de jeu
  activeDebrief: CoopDecisionFeedback | null = null;
  private lastHandledDecisionId: string | null = null;

  // Notification collaborative
  collabNotice = '';
  collabNoticeType: 'info' | 'success' | 'neutral' = 'info';
  private noticeTimer: any = null;

  // Replay & Remédiation
  activeReplaySnapshot: any = null;
  remediationActivity: VisualActivityPrompt | null = null;
  visualChallengeCompleted = false;

  // Mode animation graphique
  chartRevealMode: 'instant' | 'animate' = 'instant';
  chartRevealTrigger = 0;

  // Coach IA state
  coachQuestion = '';
  coachMessage = '';
  coachLoading = false;
  coachIsFallback = false;
  isVoicePlaying = false;

  // Rôles additionnels Escouade 4J (Analyste & Stratège)
  analystSignal = 'RESISTANCE REJECTION / VOLATILITY';
  analystBias = 'CAUTION / PROTECTION';
  analystNote = '';
  strategistMaxExposure = 15;
  strategistStopLossRequired = true;
  strategistNote = '';
  strategistEndorseComment = '';

  // Outils contextuels sous le graphique (fermés par défaut pour préserver l'espace du graphique)
  activeToolTab: 'none' | 'orderbook' | 'minilesson' | 'challenge' | 'history' = 'none';
  activeMiniLessonTopic: MiniLessonTopic = 'ORDER_BOOK';

  // Panneau latéral intelligent (Zone 4) & Briefing compact (Zone 2)
  activeSideTab: 'action' | 'coach' | 'chat' = 'action';
  briefingExpanded = false;
  unreadChatCount = 0;
  showSystemEvents = false;

  // Lot 1 : Constructeur de stratégie libre du Trader (avec compatibilité choix guidés)
  strategyMode: 'free' | 'guided' = 'free';
  freeAction: 'BUY_PERCENT' | 'SHORT_PERCENT' | 'HOLD' | 'SELL_ALL' = 'BUY_PERCENT';
  freeCapitalPercent = 10;
  freeStopLossPrice: number | null = null;
  freeTakeProfitPrice: number | null = null;
  pricePickerTarget: 'SL' | 'TP' | null = null;
  expiredReasonNotice = '';
  private wasInProgress = false;

  constructor(
    private roomService: TradingRoomService,
    private voiceCopilot: VoiceCopilotService,
    public soundService: CoopSoundService,
    private cd: ChangeDetectorRef
  ) {}

  private scrollToMissionTop(): void {
    if (typeof window !== 'undefined' && typeof window.scrollTo === 'function') {
      window.scrollTo({ top: 0, behavior: 'auto' });
      setTimeout(() => window.scrollTo({ top: 0, behavior: 'auto' }), 0);
    }
  }

  ngOnInit(): void {
    this.roomState = this.initialState;
    this.chatMessages = [...(this.initialState.recentChat || [])];
    if (this.isDuelMode) {
      this.strategyMode = 'free';
    }
    this.syncDefaultChoice();

    if (this.initialState?.duelId && !this.duelState) {
      this.roomService.getMyDuel().pipe(takeUntil(this.destroy$)).subscribe({
        next: (resp: any) => {
          if (resp?.data) {
            this.duelState = resp.data;
            this.roomService.pushDuelState(resp.data);
            this.cd.detectChanges();
          }
        },
        error: () => {}
      });
    }

    this.roomService.duelState$.pipe(takeUntil(this.destroy$)).subscribe((duel) => {
      if (!duel) return;
      this.duelState = duel;
      if (this.isDuelMode) {
        this.strategyMode = 'free';
      }
      this.cd.detectChanges();
    });

    if (this.initialState?.status === 'IN_PROGRESS') {
      this.wasInProgress = true;
      this.scrollToMissionTop();
    }

    if (this.initialState.lastDecisionFeedback?.decisionId) {
      this.lastHandledDecisionId = this.initialState.lastDecisionFeedback.decisionId;
      this.activeDebrief = this.initialState.lastDecisionFeedback;
    }

    // Suivi de la synthèse vocale pour l'animation d'ondes
    this.voiceCopilot.isSpeaking$.pipe(takeUntil(this.destroy$)).subscribe((speaking) => {
      this.isVoicePlaying = speaking;
      this.cd.detectChanges();
    });

    this.roomService.roomState$.pipe(takeUntil(this.destroy$)).subscribe((state) => {
      if (!state) return;
      const prevStep = this.roomState?.currentStep;
      const stepChanged = state.currentStep !== prevStep;
      const prevEvent = state.eventType;
      const enteredInProgress = !this.wasInProgress && state.status === 'IN_PROGRESS';
      if (state.status === 'IN_PROGRESS') {
        this.wasInProgress = true;
      }
      this.roomState = state;
      if (this.isDuelMode) {
        this.strategyMode = 'free';
      }

      if (enteredInProgress) {
        this.scrollToMissionTop();
      }

      this.handleCollaborativeEvent(prevEvent, state);

      if (stepChanged) {
        this.selectedChoiceId = '';
        this.proposedRationale = '';
        this.freeStopLossPrice = null;
        this.freeTakeProfitPrice = null;
        this.pricePickerTarget = null;
        this.expiredReasonNotice = '';
        this.showRejectForm = false;
        this.rejectionReason = '';
        this.analystNote = '';
        this.strategistNote = '';
        this.strategistEndorseComment = '';
        this.syncDefaultChoice();
        this.soundService.play('STEP_CHANGE');
        this.requestCoachBriefing();
      }

      const fb = state.lastDecisionFeedback;
      if (fb && fb.decisionId && fb.decisionId !== this.lastHandledDecisionId) {
        this.lastHandledDecisionId = fb.decisionId;
        this.activeDebrief = fb;
        this.activeReplaySnapshot = null;
        this.remediationActivity = null;

        if (fb.stepPnl >= 0) {
          this.soundService.play('CAPITAL_CHANGE_POS');
        } else {
          this.soundService.play('CAPITAL_CHANGE_NEG');
        }

        this.chartRevealMode = 'animate';
        this.chartRevealTrigger++;
      }

      if (state.status === 'COMPLETED' && state.scoringSummary) {
        if (state.scoringSummary.passed) {
          this.soundService.play('MISSION_SUCCESS');
        } else {
          this.soundService.play('MISSION_FAIL');
        }
        this.requestCoachDebrief();
      }
      this.cd.detectChanges();
    });

    this.roomService.chatMessages$.pipe(takeUntil(this.destroy$)).subscribe((msg) => {
      this.chatMessages.push(msg);
      if (this.chatMessages.length > 100) this.chatMessages.shift();
      if (!msg.systemMessage && this.activeSideTab !== 'chat' && msg.senderUserId !== this.currentUserId) {
        this.unreadChatCount++;
      }
      this.cd.detectChanges();
      this.scrollChatToBottom();
    });

    this.roomService.connected$.pipe(takeUntil(this.destroy$)).subscribe((c) => {
      this.wsConnected = c;
      this.cd.detectChanges();
    });

    this.roomService.error$.pipe(takeUntil(this.destroy$)).subscribe((err) => {
      this.showError(err);
    });

    this.requestCoachBriefing();
  }

  // ==================== COMPUTED HUD & GAMING ====================

  get roomPlayers(): CoopPlayerDto[] {
    if (!this.roomState) return [];
    if (this.roomState.players && this.roomState.players.length > 0) {
      return this.roomState.players;
    }
    return [this.roomState.player1, this.roomState.player2, this.roomState.player3, this.roomState.player4]
      .filter((p): p is CoopPlayerDto => !!p);
  }

  get isSquadMode(): boolean {
    return this.roomState?.roomMode === 'SQUAD' || (this.roomState?.maxPlayers ?? 2) === 4;
  }

  get myPlayer(): CoopPlayerDto | null {
    if (!this.roomState || !this.currentUserId) return null;
    return this.roomPlayers.find(p => p.userId === this.currentUserId) ?? null;
  }

  get myRole(): PlayerRole | null {
    return this.myPlayer?.role ?? null;
  }

  get isTrader(): boolean {
    return this.myRole === 'TRADER';
  }

  get isRiskManager(): boolean {
    return this.myRole === 'RISK_MANAGER';
  }

  get isAnalyst(): boolean {
    return this.myRole === 'ANALYST';
  }

  get isStrategist(): boolean {
    return this.myRole === 'STRATEGIST';
  }

  get initialCapitalValue(): number {
    return this.roomState?.initialCapital || 10000;
  }

  get isCompleted(): boolean {
    return this.roomState.status === 'COMPLETED';
  }

  get isCancelled(): boolean {
    return this.roomState.status === 'CANCELLED';
  }

  get hasOpenPosition(): boolean {
    return this.roomState?.activePosition?.status === 'OPEN';
  }

  get canCloseActivePosition(): boolean {
    return this.hasOpenPosition && (this.isTrader || this.isRiskManager);
  }

  get compactMissionAlert(): string {
    const sit = (this.roomState?.currentStepSituation || '').trim();
    if (!sit) {
      return `Analyse ${this.roomState?.asset || 'the market'} and the risk before deciding.`;
    }
    const firstSentence = sit.split(/(?<=[.!?])\s+/)[0] || sit;
    if (firstSentence.length <= 92) {
      return firstSentence;
    }
    const cut = firstSentence.slice(0, 89);
    const lastSpace = cut.lastIndexOf(' ');
    return (lastSpace > 50 ? cut.slice(0, lastSpace) : cut) + '...';
  }

  get roleMissionObjective(): string {
    switch (this.myRole) {
      case 'RISK_MANAGER':
        return 'Check the proposed size and the drawdown, and reject any exposure without a Stop-Loss if the risk is excessive.';
      case 'ANALYST':
        return 'Identify the dominant technical signal on the chart and share your bias with the team.';
      case 'STRATEGIST':
        return 'Set the maximum exposure cap and give your view on the proposed orders.';
      default:
        return 'Analyse the chart and the risk, then submit a quantified, justified decision to the Risk Manager.';
    }
  }

  get studentChatMessages(): CoopChatMessage[] {
    return this.chatMessages.filter(m => !m.systemMessage);
  }

  get systemChatMessages(): CoopChatMessage[] {
    return this.chatMessages.filter(m => m.systemMessage);
  }

  get coopChartLevels(): { price: number; label: string; color?: string; dashed?: boolean }[] {
    const levels: { price: number; label: string; color?: string; dashed?: boolean }[] = [];
    const active = this.roomState?.activePosition;
    if (active && active.status === 'OPEN') {
      if (active.takeProfitPrice && active.takeProfitPrice > 0) {
        levels.push({ price: active.takeProfitPrice, label: 'TP', color: '#089981', dashed: true });
      }
      return levels;
    }
    const pending = this.roomState?.pendingDecision;
    if (pending && pending.status === 'PROPOSED') {
      if (pending.takeProfitPrice && pending.takeProfitPrice > 0) {
        levels.push({ price: pending.takeProfitPrice, label: 'Proposed TP', color: '#089981', dashed: true });
      }
      return levels;
    }
    if (this.isTrader && this.strategyMode === 'free' && (this.freeAction === 'BUY_PERCENT' || this.freeAction === 'SHORT_PERCENT')) {
      if (this.freeTakeProfitPrice && this.freeTakeProfitPrice > 0) {
        levels.push({ price: this.freeTakeProfitPrice, label: 'TP', color: '#089981', dashed: true });
      }
    }
    return levels;
  }

  get chartEntryPrice(): number | null {
    const active = this.roomState?.activePosition;
    if (active && active.status === 'OPEN') {
      return active.entryPrice;
    }
    const pending = this.roomState?.pendingDecision;
    if (pending && pending.status === 'PROPOSED' && pending.referencePrice) {
      return pending.referencePrice;
    }
    if (this.isTrader && this.strategyMode === 'free' && (this.freeAction === 'BUY_PERCENT' || this.freeAction === 'SHORT_PERCENT')) {
      return this.roomState?.currentPrice || null;
    }
    return null;
  }

  get chartStopLossPrice(): number | null {
    const active = this.roomState?.activePosition;
    if (active && active.status === 'OPEN') {
      return active.stopLossPrice && active.stopLossPrice > 0 ? active.stopLossPrice : null;
    }
    const pending = this.roomState?.pendingDecision;
    if (pending && pending.status === 'PROPOSED') {
      if (pending.stopLossPrice && pending.stopLossPrice > 0) return pending.stopLossPrice;
      return null;
    }
    if (this.isTrader && this.strategyMode === 'free' && (this.freeAction === 'BUY_PERCENT' || this.freeAction === 'SHORT_PERCENT')) {
      return this.freeStopLossPrice && this.freeStopLossPrice > 0 ? this.freeStopLossPrice : null;
    }
    return null;
  }

  togglePricePicker(target: 'SL' | 'TP'): void {
    this.pricePickerTarget = this.pricePickerTarget === target ? null : target;
  }

  onChartPriceSelected(evt: { target: 'SL' | 'TP'; price: number }): void {
    if (evt.target === 'SL') {
      this.freeStopLossPrice = evt.price;
    } else {
      this.freeTakeProfitPrice = evt.price;
    }
    this.pricePickerTarget = null;
    this.cd.detectChanges();
  }

  setFreeAction(action: 'BUY_PERCENT' | 'SHORT_PERCENT' | 'HOLD' | 'SELL_ALL'): void {
    this.freeAction = action;
    if (action === 'HOLD' || action === 'SELL_ALL') {
      this.pricePickerTarget = null;
    }
  }

  get freeStrategyPreview(): {
    exposedEur: number;
    positionUnits: number;
    unitLabel: string;
    potentialLossEur: number | null;
    potentialGainEur: number | null;
    riskPercentOfCapital: number | null;
    riskRewardRatio: number | null;
    validationError: string | null;
    warnings: string[];
  } {
    const capital = this.roomState?.teamCapital || 10000;
    const entry = this.roomState?.currentPrice || 1.088;
    const asset = (this.roomState?.asset || 'EUR/USD').toUpperCase();
    const isDirectional = this.freeAction === 'BUY_PERCENT' || this.freeAction === 'SHORT_PERCENT';

    if (!isDirectional) {
      return {
        exposedEur: this.freeAction === 'SELL_ALL' ? capital : 0,
        positionUnits: 0,
        unitLabel: asset.startsWith('EUR/') ? 'EUR' : 'units',
        potentialLossEur: 0,
        potentialGainEur: 0,
        riskPercentOfCapital: 0,
        riskRewardRatio: null,
        validationError: null,
        warnings: []
      };
    }

    const pct = Number(this.freeCapitalPercent);
    if (!Number.isFinite(pct) || pct < 1 || pct > 100) {
      return {
        exposedEur: 0, positionUnits: 0, unitLabel: 'EUR',
        potentialLossEur: null, potentialGainEur: null, riskPercentOfCapital: null, riskRewardRatio: null,
        validationError: 'Exposure must be between 1% and 100%.', warnings: []
      };
    }

    const sl = this.freeStopLossPrice !== null && this.freeStopLossPrice !== undefined ? Number(this.freeStopLossPrice) : null;
    const tp = this.freeTakeProfitPrice !== null && this.freeTakeProfitPrice !== undefined ? Number(this.freeTakeProfitPrice) : null;
    let validationError: string | null = null;

    if (sl !== null) {
      if (!Number.isFinite(sl) || sl <= 0) {
        validationError = 'The Stop-Loss must be positive.';
      } else if (this.freeAction === 'BUY_PERCENT' && sl >= entry) {
        validationError = `For a buy, the Stop-Loss must be below ${entry.toFixed(entry > 20 ? 2 : 4)}.`;
      } else if (this.freeAction === 'SHORT_PERCENT' && sl <= entry) {
        validationError = `For a short sale, the Stop-Loss must be above ${entry.toFixed(entry > 20 ? 2 : 4)}.`;
      }
    }
    if (!validationError && tp !== null) {
      if (!Number.isFinite(tp) || tp <= 0) {
        validationError = 'The Take-Profit must be positive.';
      } else if (this.freeAction === 'BUY_PERCENT' && tp <= entry) {
        validationError = `For a buy, the Take-Profit must be above ${entry.toFixed(entry > 20 ? 2 : 4)}.`;
      } else if (this.freeAction === 'SHORT_PERCENT' && tp >= entry) {
        validationError = `For a short sale, the Take-Profit must be below ${entry.toFixed(entry > 20 ? 2 : 4)}.`;
      }
    }

    const exposedEur = Number(((capital * pct) / 100).toFixed(2));
    const eurUsdRate = 1.088;
    let positionUnits = exposedEur;
    let unitLabel = 'EUR';
    if (!asset.startsWith('EUR/')) {
      if (asset.includes('USD')) {
        positionUnits = Number(((exposedEur * eurUsdRate) / entry).toFixed(4));
        unitLabel = asset.includes('BTC') ? 'BTC' : asset.includes('ETH') ? 'ETH' : 'units';
      } else {
        positionUnits = Number((exposedEur / entry).toFixed(4));
        unitLabel = 'units';
      }
    }

    const calcMoveEur = (target: number): number => {
      const diff = Math.abs(target - entry);
      if (asset.startsWith('EUR/')) {
        return Number(((positionUnits * diff) / target).toFixed(2));
      }
      if (asset.includes('USD')) {
        return Number(((positionUnits * diff) / eurUsdRate).toFixed(2));
      }
      return Number((positionUnits * diff).toFixed(2));
    };

    const potentialLossEur = (!validationError && sl !== null && sl > 0) ? calcMoveEur(sl) : null;
    const potentialGainEur = (!validationError && tp !== null && tp > 0) ? calcMoveEur(tp) : null;
    const riskPercentOfCapital = potentialLossEur !== null ? Number(((potentialLossEur / capital) * 100).toFixed(2)) : null;
    const riskRewardRatio = (potentialLossEur !== null && potentialGainEur !== null && potentialLossEur > 0)
      ? Number((potentialGainEur / potentialLossEur).toFixed(2))
      : null;

    const warnings: string[] = [];
    if (sl === null) warnings.push('No Stop-Loss set.');
    if (pct > 25) warnings.push('Exposure > 25% of capital.');
    if (riskPercentOfCapital !== null && riskPercentOfCapital > 2) warnings.push(`SL risk (${riskPercentOfCapital}%) > recommended 2%.`);
    if (riskRewardRatio !== null && riskRewardRatio < 1.5) warnings.push(`Ratio R:R (${riskRewardRatio}) < 1.5.`);

    return {
      exposedEur,
      positionUnits,
      unitLabel,
      potentialLossEur,
      potentialGainEur,
      riskPercentOfCapital,
      riskRewardRatio,
      validationError,
      warnings
    };
  }

  get canSubmitTraderDecision(): boolean {
    if (this.loading) return false;
    if (this.strategyMode === 'guided') return !!this.selectedChoiceId;
    return !this.freeStrategyPreview.validationError;
  }

  setSideTab(tab: 'action' | 'coach' | 'chat'): void {
    this.activeSideTab = tab;
    if (tab === 'chat') {
      this.unreadChatCount = 0;
      this.scrollChatToBottom();
    }
  }

  toggleBottomTool(tab: 'orderbook' | 'minilesson' | 'challenge' | 'history'): void {
    this.activeToolTab = this.activeToolTab === tab ? 'none' : tab;
  }

  openCoachFromChart(prompt?: string): void {
    this.activeSideTab = 'coach';
    if (prompt && prompt.trim()) {
      this.coachQuestion = prompt;
      this.askCoach();
    }
  }

  get activeTurnLabel(): string {
    if (this.roomState.pendingDecision && this.roomState.pendingDecision.status === 'PROPOSED') {
      return 'Risk Manager’s turn (Approval)';
    }
    if (this.isSquadMode && !this.roomState.analystBrief && !this.roomState.strategistPlan) {
      return 'Floor Preparation & Trader Order';
    }
    return 'Trader’s turn (Proposal)';
  }

  get isMyTurn(): boolean {
    if (this.isAnalyst || this.isStrategist) {
      return true;
    }
    if (this.roomState.pendingDecision && this.roomState.pendingDecision.status === 'PROPOSED') {
      return this.isRiskManager;
    }
    return this.isTrader;
  }

  get portfolioHealthPercent(): number {
    const initial = this.initialCapitalValue;
    const current = this.roomState?.teamCapital ?? initial;
    const pct = (current / initial) * 100;
    return Math.max(0, Math.min(100, Math.round(pct)));
  }

  get portfolioHealthClass(): string {
    const h = this.portfolioHealthPercent;
    if (h >= 90) return 'health-high';
    if (h >= 60) return 'health-med';
    return 'health-crit';
  }

  get finalRank(): { rank: string; color: string; label: string } {
    const score = this.roomState?.scoringSummary?.finalScore ?? 0;
    if (score >= 90) return { rank: 'S', color: '#f59e0b', label: 'Elite Rank' };
    if (score >= 80) return { rank: 'A', color: '#4ade80', label: 'Expert Rank' };
    if (score >= 70) return { rank: 'B', color: '#c7cbd1', label: 'Confirmed Rank' };
    if (score >= 55) return { rank: 'C', color: '#f59e0b', label: 'Making progress' };
    return { rank: 'D', color: '#f87171', label: 'Skill to strengthen' };
  }

  get postMissionCoachAdvice(): {
    headline: string;
    reason: string;
    targetScenarioCode: string;
    targetScenarioLabel: string;
  } {
    const s = this.roomState?.scoringSummary;
    if (!s) {
      return {
        headline: 'Keep practising on targeted scenarios.',
        reason: 'Regular practice strengthens your risk management and technical analysis reflexes.',
        targetScenarioCode: 'EXERCISE_RISK_SIZING',
        targetScenarioLabel: 'Risk Management & Position Sizing'
      };
    }
    const penalties = (s.penaltiesApplied || []).join(' ').toUpperCase();
    if (penalties.includes('STOP_LOSS') || s.riskManagementScore < 70) {
      return {
        headline: 'Priority: automatic protection and position size',
        reason: 'Some exposures lacked a Stop-Loss or exceeded the safety threshold. This Solo exercise builds that reflex in 3 steps.',
        targetScenarioCode: 'EXERCISE_RISK_SIZING',
        targetScenarioLabel: 'Risk Sizing & Stop-Loss Exercise'
      };
    }
    if (s.disciplineScore < 70) {
      return {
        headline: 'Priority: signal filtering & entry discipline',
        reason: 'Waiting for volume confirmation before committing capital clearly improves your team’s accuracy.',
        targetScenarioCode: 'EXERCISE_BREAKOUT_CONFIRMATION',
        targetScenarioLabel: 'Microstructure & Confirmation Breakout'
      };
    }
    if ((s.maxDrawdownPercent ?? 0) > 6 || s.pnlScore < 65) {
      return {
        headline: 'Consolidation: controlling drawdown in high volatility',
        reason: 'Practise reducing exposure during liquidity shocks before aiming for returns.',
        targetScenarioCode: 'SIMULATION_FLASH_CRASH',
        targetScenarioLabel: 'Liquidity Crisis Simulation'
      };
    }
    return {
      headline: 'Great coordination! Move on to multi-step trend following.',
      reason: 'Your risk discipline is solid. Now work on scaling out of profits progressively.',
      targetScenarioCode: 'SIMULATION_TREND_FOLLOWING',
      targetScenarioLabel: 'Trend Following Simulation'
    };
  }

  get chartSeedId(): number {
    return Math.max(1, Math.abs(Number(this.roomState.seed || 77)) % 100000);
  }

  get orderBookBids(): { price: number; volume: number }[] {
    const p = this.roomState.currentPrice || 1.088;
    const tick = p > 20 ? 0.05 : 0.0002;
    return [
      { price: Number((p - tick).toFixed(4)), volume: 140 },
      { price: Number((p - tick * 2).toFixed(4)), volume: 320 },
      { price: Number((p - tick * 4).toFixed(4)), volume: 680 }
    ];
  }

  get orderBookAsks(): { price: number; volume: number }[] {
    const p = this.roomState.currentPrice || 1.088;
    const tick = p > 20 ? 0.05 : 0.0002;
    return [
      { price: Number((p + tick).toFixed(4)), volume: 110 },
      { price: Number((p + tick * 2).toFixed(4)), volume: 260 },
      { price: Number((p + tick * 4).toFixed(4)), volume: 590 }
    ];
  }

  get currentVisualActivity(): VisualActivityPrompt {
    const price = this.roomState.currentPrice || 1.088;
    return {
      id: `COOP_STEP_${this.roomState.currentStep}`,
      type: 'ORDER_BOOK',
      title: `Step ${this.roomState.currentStep} — Order Book Analysis`,
      question: 'Before confirming your decision, identify the main risk visible in this order book during a volatility spike:',
      asset: this.roomState.asset || 'EUR/USD',
      currentPrice: price,
      situation: this.roomState.currentStepSituation,
      orderBook: { bids: this.orderBookBids, asks: this.orderBookAsks },
      options: [
        { key: 'A', label: 'Wider Bid-Ask spread and thin liquidity at the 1st level: slippage risk' },
        { key: 'B', label: 'No impact on the execution price' },
        { key: 'C', label: 'A negative spread guarantees an immediate profit' },
        { key: 'D', label: 'Order book volume blocks Stop-Losses' }
      ],
      correctKey: 'A',
      explanation: 'In times of stress, depth at the first level shrinks and the spread widens, significantly increasing the market impact cost.'
    };
  }

  getChoiceActionTheme(action: string): 'buy' | 'sell' | 'wait' | 'close' {
    if (action === 'BUY_PERCENT') return 'buy';
    if (action === 'SHORT_PERCENT') return 'sell';
    if (action === 'HOLD') return 'wait';
    return 'close';
  }

  openReplay(snapshot: any): void {
    this.activeReplaySnapshot = snapshot;
    this.remediationActivity = null;
    this.cd.detectChanges();
  }

  closeReplayPanel(): void {
    this.activeReplaySnapshot = null;
    this.voiceCopilot.stopSpeaking();
    this.cd.detectChanges();
  }

  openRemediationForRule(ruleCode: string): void {
    const price = this.roomState.currentPrice || 1.088;
    if (ruleCode === 'STOP_LOSS_MANDATORY' || ruleCode === 'PROTECTIVE_STOP_REQUIRED') {
      this.remediationActivity = {
        id: 'REM_SL_' + Date.now(),
        type: 'ORDER_BOOK',
        title: 'Remediation Workshop: The Non-Negotiable Stop-Loss Rule',
        question: 'Why is it essential to place a Stop-Loss as soon as you enter the order in a volatile market?',
        asset: this.roomState.asset || 'EUR/USD',
        currentPrice: price,
        situation: 'A risk management reminder in real conditions.',
        orderBook: { bids: this.orderBookBids, asks: this.orderBookAsks },
        options: [
          { key: 'A', label: 'To mathematically cap the maximum loss the team can bear' },
          { key: 'B', label: 'To stop the broker from charging fees' },
          { key: 'C', label: 'To guarantee the order will be a winner' },
          { key: 'D', label: 'The Stop-Loss is optional if the Risk Manager is watching the screen' }
        ],
        correctKey: 'A',
        explanation: 'A Stop-Loss placed below the invalidation level (support) automatically limits the maximum loss if the market moves the wrong way.'
      };
    }
    this.cd.detectChanges();
  }

  speakDebrief(fb: CoopDecisionFeedback): void {
    const text = fb.coachExplanation || fb.explanation;
    if (!text) return;
    this.voiceCopilot.stopSpeaking();
    this.voiceCopilot.speak(text);
  }

  // ==================== TRADER & RISK MANAGER ACTIONS ====================

  selectChoice(choice: CoopChoiceOption): void {
    this.selectedChoiceId = choice.choiceId;
    this.soundService.play('COUNTDOWN_TICK');
  }

  proposeDecision(): void {
    if (!this.isTrader || this.loading || this.hasOpenPosition) return;
    this.expiredReasonNotice = '';

    if (this.strategyMode === 'guided') {
      if (!this.selectedChoiceId) return;
      this.loading = true;
      this.errorMsg = '';
      this.roomService.proposeDecision(this.selectedChoiceId, this.proposedRationale).subscribe({
        next: (resp) => {
          this.loading = false;
          this.soundService.play('DECISION_PROPOSE');
          if (resp?.data) this.roomState = resp.data;
          this.cd.detectChanges();
        },
        error: (err) => {
          this.loading = false;
          this.soundService.play('DECISION_REJECT');
          this.showError(err?.error?.message || 'Unable to submit the proposal.');
        }
      });
      return;
    }

    if (this.freeStrategyPreview.validationError) {
      this.showError(this.freeStrategyPreview.validationError);
      return;
    }
    this.loading = true;
    this.errorMsg = '';
    const isDirectional = this.freeAction === 'BUY_PERCENT' || this.freeAction === 'SHORT_PERCENT';
    this.roomService.proposeDecision({
      action: this.freeAction,
      capitalPercent: isDirectional ? Number(this.freeCapitalPercent) : (this.freeAction === 'SELL_ALL' ? 100 : 0),
      stopLossPrice: isDirectional && this.freeStopLossPrice ? Number(this.freeStopLossPrice) : null,
      takeProfitPrice: isDirectional && this.freeTakeProfitPrice ? Number(this.freeTakeProfitPrice) : null,
      rationale: this.proposedRationale
    }).subscribe({
      next: (resp) => {
        this.loading = false;
        this.pricePickerTarget = null;
        this.soundService.play('DECISION_PROPOSE');
        if (resp?.data) this.roomState = resp.data;
        this.cd.detectChanges();
      },
      error: (err) => {
        this.loading = false;
        this.soundService.play('DECISION_REJECT');
        this.showError(err?.error?.message || 'Invalid strategy parameters.');
      }
    });
  }

  requestDecisionCorrection(): void {
    this.showRejectForm = true;
    if (!this.rejectionReason.trim()) {
      this.rejectionReason = 'Correction requested: adjust the exposure or add a Stop-Loss.';
    }
  }

  approveDecision(): void {
    if (!this.isRiskManager || this.loading) return;
    this.loading = true;
    this.errorMsg = '';

    this.roomService.approveDecision().subscribe({
      next: (resp) => {
        this.loading = false;
        this.soundService.play('DECISION_APPROVE');
        if (resp?.data) this.roomState = resp.data;
        this.cd.detectChanges();
      },
      error: (err) => {
        this.loading = false;
        this.soundService.play('DECISION_REJECT');
        this.showError(err?.error?.message || 'Error during approval.');
      }
    });
  }

  rejectDecision(): void {
    if (!this.isRiskManager || this.loading) return;
    this.loading = true;
    this.errorMsg = '';

    this.roomService.rejectDecision(this.rejectionReason).subscribe({
      next: (resp) => {
        this.loading = false;
        this.showRejectForm = false;
        this.rejectionReason = '';
        this.soundService.play('DECISION_REJECT');
        if (resp?.data) this.roomState = resp.data;
        this.cd.detectChanges();
      },
      error: (err) => {
        this.loading = false;
        this.showError(err?.error?.message || 'Error during rejection.');
      }
    });
  }

  closeActivePosition(): void {
    if (!this.canCloseActivePosition || this.loading) return;
    this.loading = true;
    this.errorMsg = '';
    this.roomService.closeActivePosition().subscribe({
      next: (resp) => {
        this.loading = false;
        if (resp?.data) this.roomState = resp.data;
        this.cd.detectChanges();
      },
      error: (err) => {
        this.loading = false;
        this.showError(err?.error?.message || 'Unable to close the position.');
      }
    });
  }

  submitAnalystBrief(): void {
    if (!this.isAnalyst || this.loading) return;
    this.loading = true;
    this.roomService.submitAnalystBrief(this.analystSignal, this.analystBias, this.analystNote).subscribe({
      next: (resp) => {
        this.loading = false;
        this.soundService.play('DECISION_PROPOSE');
        if (resp?.data) this.roomState = resp.data;
        this.cd.detectChanges();
      },
      error: (err) => {
        this.loading = false;
        this.showError(err?.error?.message || 'Error publishing the Analyst brief.');
      }
    });
  }

  submitStrategistPlan(): void {
    if (!this.isStrategist || this.loading) return;
    this.loading = true;
    this.roomService.submitStrategistPlan(this.strategistMaxExposure, this.strategistStopLossRequired, this.strategistNote).subscribe({
      next: (resp) => {
        this.loading = false;
        this.soundService.play('DECISION_PROPOSE');
        if (resp?.data) this.roomState = resp.data;
        this.cd.detectChanges();
      },
      error: (err) => {
        this.loading = false;
        this.showError(err?.error?.message || 'Error publishing the Strategist plan.');
      }
    });
  }

  endorsePendingDecision(endorse: boolean): void {
    if (!this.isStrategist || this.loading) return;
    this.loading = true;
    this.roomService.endorseDecision(endorse, this.strategistEndorseComment).subscribe({
      next: (resp) => {
        this.loading = false;
        this.soundService.play(endorse ? 'DECISION_APPROVE' : 'DECISION_REJECT');
        if (resp?.data) this.roomState = resp.data;
        this.cd.detectChanges();
      },
      error: (err) => {
        this.loading = false;
        this.showError(err?.error?.message || 'Error submitting the Strategist view.');
      }
    });
  }

  get selectedChoice(): CoopChoiceOption | null {
    return this.roomState?.availableChoices?.find(c => c.choiceId === this.selectedChoiceId) ?? null;
  }

  estimatedExposureEur(capitalPercent?: number): number {
    if (!capitalPercent || !this.roomState.teamCapital) return 0;
    return (this.roomState.teamCapital * capitalPercent) / 100;
  }

  // ==================== CHAT ====================

  sendChat(): void {
    const content = this.chatInput.trim();
    if (!content) return;
    this.chatInput = '';
    this.roomService.sendChatMessage(content).subscribe({
      error: (err) => this.showError(err?.error?.message || 'Sending error.')
    });
  }

  sendQuickChat(text: string): void {
    if (!text.trim()) return;
    this.roomService.sendChatMessage(text.trim()).subscribe({
      error: (err) => this.showError(err?.error?.message || 'Sending error.')
    });
  }

  get quickChatSuggestions(): string[] {
    if (this.isRiskManager) {
      return [
        'Send your proposal with a Stop-Loss.',
        'Risk too high on this candle.',
        'Exposure OK, you can submit.'
      ];
    }
    if (this.isAnalyst) {
      return [
        'Seller rejection detected below resistance.',
        'Caution: wider spread in the order book.'
      ];
    }
    if (this.isStrategist) {
      return [
        'Let us stay under the exposure cap.',
        'Stop-Loss mandatory for this step.'
      ];
    }
    return [
      'What size do you suggest here?',
      'I am protecting with a Stop-Loss below S1.',
      'I am waiting for confirmation before entering.'
    ];
  }

  get chatTargetLabel(): string {
    const partner = this.roomPlayers.find(p => p.userId !== this.currentUserId);
    if (!this.isSquadMode && partner) {
      return `Message ${partner.pseudo} (${this.getRoleShortLabel(partner.role)})...`;
    }
    return 'Write a message to the team...';
  }

  getPlayerRoleShort(userId?: number | null): string {
    if (!userId) return '';
    const p = this.roomPlayers.find(pl => pl.userId === userId);
    return p ? this.getRoleShortLabel(p.role) : '';
  }

  formatSystemEvent(raw: string): string {
    if (!raw) return '';
    return raw
      .replace(/BUY_PERCENT/g, 'Buy')
      .replace(/SHORT_PERCENT/g, 'Short sale')
      .replace(/SELL_ALL/g, 'Full close')
      .replace(/HOLD/g, 'Wait')
      .replace(/SANS Stop-Loss/g, 'without Stop-Loss')
      .replace(/WITHOUT stop-loss/g, 'without Stop-Loss')
      .replace(/\.00%/g, '%');
  }

  onChatKeyDown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      this.sendChat();
    }
  }

  // ==================== COACH IA VOCAL ====================

  requestCoachBriefing(): void {
    const step = this.roomState?.currentStep || 1;
    const asset = this.roomState?.asset || 'EUR/USD';
    const price = (this.roomState?.currentPrice || 1.088).toFixed(4);

    if (step === 1) {
      this.coachMessage = `On ${asset} (${price}), the spread is wide: favour a confirmed entry or strict Stop-Loss protection before committing capital.`;
    } else if (step === 2) {
      this.coachMessage = `Price is stabilising: a controlled pullback lets you size the position below 15% with a reward/risk ratio >= 1:2.`;
    } else {
      this.coachMessage = `Target zone reached: consider securing the team's gains to protect the final drawdown.`;
    }

    this.coachLoading = true;
    this.voiceCopilot
      .askSimulatorCoach({
        action: 'BRIEFING',
        scenarioCode: this.roomState?.scenarioCode,
        playerRole: this.myRole || 'TRADER',
        asset: this.roomState.asset || 'EUR/USD',
        currentPrice: this.roomState.currentPrice || 1.088,
        stepIndex: this.roomState.currentStep || 1,
        totalSteps: this.roomState.totalSteps || 3,
        situation: this.roomState.currentStepSituation || ''
      })
      .subscribe({
        next: (resp) => {
          this.coachLoading = false;
          this.coachIsFallback = !!resp?.data?.is_demo_mode;
          const text = resp?.data?.display_text || resp?.data?.spoken_response;
          if (text && text.trim().length > 15) {
            this.coachMessage = text;
          }
          this.cd.detectChanges();
        },
        error: () => {
          this.coachLoading = false;
          this.coachIsFallback = true;
          this.cd.detectChanges();
        }
      });
  }

  requestCoachHint(): void {
    this.coachLoading = true;
    this.voiceCopilot
      .askSimulatorCoach({
        action: 'ASK',
        scenarioCode: this.roomState?.scenarioCode,
        playerRole: this.myRole || 'TRADER',
        asset: this.roomState.asset || 'EUR/USD',
        currentPrice: this.roomState.currentPrice || 1.088,
        stepIndex: this.roomState.currentStep || 1,
        totalSteps: this.roomState.totalSteps || 3,
        situation: this.roomState.currentStepSituation || '',
        userQuestion: 'Give me a learning hint without revealing the answer directly: what should I watch here?'
      })
      .subscribe({
        next: (resp) => {
          this.coachLoading = false;
          this.coachIsFallback = !!resp?.data?.is_demo_mode;
          this.coachMessage = resp?.data?.display_text || resp?.data?.spoken_response || 'Check the spread and the position size.';
          this.cd.detectChanges();
        },
        error: () => {
          this.coachLoading = false;
          this.coachIsFallback = true;
          this.coachMessage = 'Hint: prioritise capital protection (Stop-Loss and moderate size) during a volatility spike.';
          this.cd.detectChanges();
        }
      });
  }

  askCoach(): void {
    const q = this.coachQuestion.trim();
    if (!q) return;
    this.coachQuestion = '';
    this.coachLoading = true;
    this.voiceCopilot
      .askSimulatorCoach({
        action: 'ASK',
        scenarioCode: this.roomState?.scenarioCode,
        playerRole: this.myRole || 'TRADER',
        asset: this.roomState.asset || 'EUR/USD',
        currentPrice: this.roomState.currentPrice || 1.088,
        stepIndex: this.roomState.currentStep || 1,
        totalSteps: this.roomState.totalSteps || 3,
        situation: this.roomState.currentStepSituation || '',
        userQuestion: q
      })
      .subscribe({
        next: (resp) => {
          this.coachLoading = false;
          this.coachIsFallback = !!resp?.data?.is_demo_mode;
          this.coachMessage = resp?.data?.display_text || resp?.data?.spoken_response || 'Here is my analysis.';
          this.cd.detectChanges();
        },
        error: () => {
          this.coachLoading = false;
          this.coachIsFallback = true;
          this.coachMessage = 'Coach IA temporarily unavailable (local fallback mode).';
          this.cd.detectChanges();
        }
      });
  }

  speakCoachMessage(): void {
    if (!this.coachMessage) return;
    if (this.isVoicePlaying) {
      this.voiceCopilot.stopSpeaking();
    } else {
      this.voiceCopilot.stopSpeaking();
      this.voiceCopilot.speak(this.coachMessage);
    }
  }

  private requestCoachDebrief(): void {
    if (!this.roomState.scoringSummary) return;
    const s = this.roomState.scoringSummary;
    this.coachMessage = `Team debrief: Score ${s.finalScore}/100 (Discipline ${s.disciplineScore}%, Risk ${s.riskManagementScore}%, PnL ${s.pnlScore}%). ${s.whyExplanation || ''}`;
  }

  get isDuelMode(): boolean {
    return !!this.roomState?.duelId || !!this.duelState;
  }

  get myDuelTeamCode(): 'A' | 'B' | null {
    return (this.roomState?.duelTeam as 'A' | 'B' | null)
      || (this.duelState?.myTeam as 'A' | 'B' | null)
      || null;
  }

  get duelOutcomeLabel(): string {
    const w = this.duelState?.winnerTeam;
    if (w === 'DRAW') return 'PERFECT TIE';
    if (w === 'TEAM_A') {
      return this.myDuelTeamCode === 'A' ? 'VICTORY — TEAM A' : 'DEFEAT — TEAM A WINS';
    }
    if (w === 'TEAM_B') {
      return this.myDuelTeamCode === 'B' ? 'VICTORY — TEAM B' : 'DEFEAT — TEAM B WINS';
    }
    return 'WAITING FOR THE FINAL RANKING';
  }

  // ==================== NAVIGATION & HELPERS ====================

  private exitRoomAndRun(onDone: () => void): void {
    this.voiceCopilot.stopSpeaking();
    const obs = this.isDuelMode ? this.roomService.leaveDuel() : this.roomService.leaveRoom();
    const finalize = () => {
      this.roomService.disconnectWs();
      this.roomService.pushRoomState(null);
      this.roomService.pushDuelState(null);
      onDone();
    };
    obs.subscribe({ next: finalize, error: finalize });
  }

  leaveRoom(): void {
    this.exitRoomAndRun(() => this.backToArena.emit());
  }

  replayMission(): void {
    this.exitRoomAndRun(() => this.replayRequested.emit());
  }

  practiceRecommendedScenario(): void {
    const targetCode = this.postMissionCoachAdvice.targetScenarioCode;
    this.exitRoomAndRun(() => this.practiceScenarioRequested.emit(targetCode));
  }

  dismissDebrief(): void {
    this.activeDebrief = null;
    this.cd.detectChanges();
  }

  openMiniLesson(topic: string): void {
    if (topic === 'STOP_LOSS' || topic === 'CANDLES' || topic === 'ORDER_BOOK') {
      this.activeMiniLessonTopic = topic;
    } else {
      this.activeMiniLessonTopic = 'ORDER_BOOK';
    }
    this.activeToolTab = 'minilesson';
    this.cd.detectChanges();
  }

  getRoleLabel(role: string): string {
    switch (role) {
      case 'TRADER': return 'Trader';
      case 'RISK_MANAGER': return 'Risk Manager';
      case 'ANALYST': return 'Analyst';
      case 'STRATEGIST': return 'Strategist';
      default: return role;
    }
  }

  getRoleShortLabel(role: string): string {
    switch (role) {
      case 'TRADER': return 'Trader';
      case 'RISK_MANAGER': return 'Risk Mgr';
      case 'ANALYST': return 'Analyst';
      case 'STRATEGIST': return 'Strategist';
      default: return role;
    }
  }

  getRoleAvatarClass(role: string): string {
    switch (role) {
      case 'RISK_MANAGER': return 'av-green';
      case 'ANALYST': return 'av-gold';
      case 'STRATEGIST': return 'av-silver';
      default: return 'av-white';
    }
  }

  isPlayerTurnActive(role: string): boolean {
    const pending = this.roomState?.pendingDecision;
    if (pending && pending.status === 'PROPOSED') {
      return role === 'RISK_MANAGER' || (role === 'STRATEGIST' && pending.strategistStatus === 'PENDING');
    }
    return role === 'TRADER';
  }

  getActionLabel(action: string): string {
    const map: Record<string, string> = {
      BUY_PERCENT: 'Buy',
      SHORT_PERCENT: 'Short sale',
      SELL_ALL: 'Full close',
      HOLD: 'Wait / Observe'
    };
    return map[action] || action;
  }

  formatTime(iso: string): string {
    if (!iso) return '';
    return new Date(iso).toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' });
  }

  private handleCollaborativeEvent(eventType: string, state: CoopRoomState): void {
    switch (eventType) {
      case 'FLOOR_ANALYST_BRIEF':
        this.setCollabNotice(
          `Analyst brief published (${state.analystBrief?.recommendedBias || 'Live signal'}).`,
          'info'
        );
        break;
      case 'FLOOR_STRATEGIST_PLAN':
        this.setCollabNotice(
          `Strategist plan updated (Max ${state.strategistPlan?.maxExposurePercent ?? 15}%).`,
          'info'
        );
        break;
      case 'DECISION_ENDORSED':
        this.setCollabNotice(
          `Strategist view recorded (${state.pendingDecision?.strategistStatus === 'ENDORSED' ? 'Endorsed' : 'Point of attention'}).`,
          'neutral'
        );
        break;
      case 'DECISION_PROPOSED':
        this.expiredReasonNotice = '';
        this.setCollabNotice(
          `${state.pendingDecision?.proposedByPseudo || 'The Trader'} sent a proposal to the Risk Manager.`,
          'info'
        );
        break;
      case 'PROPOSAL_EXPIRED':
        this.expiredReasonNotice = state.pendingDecision?.rejectionReason || 'Proposal expired following a market move.';
        this.setCollabNotice(this.expiredReasonNotice, 'neutral');
        break;
      case 'POSITION_OPENED':
        this.expiredReasonNotice = '';
        this.pricePickerTarget = null;
        this.setCollabNotice(
          `Position opened @ ${state.activePosition?.entryPrice ?? state.currentPrice} — live SL/TP monitoring.`,
          'success'
        );
        break;
      case 'POSITION_CLOSED': {
        const fb = state.lastDecisionFeedback;
        const pnl = fb?.stepPnl ?? 0;
        const sign = pnl >= 0 ? '+' : '';
        this.setCollabNotice(
          `${fb?.explanation || 'Position closed'} (${sign}${pnl.toFixed(2)} €).`,
          pnl >= 0 ? 'success' : 'neutral'
        );
        break;
      }
      case 'DECISION_EXECUTED':
        this.setCollabNotice('Decision confirmed and executed by the server for the whole team.', 'success');
        break;
      case 'DECISION_REJECTED':
        this.setCollabNotice(
          `Proposal returned for revision: ${state.pendingDecision?.rejectionReason || 'adjustment requested'}.`,
          'neutral'
        );
        break;
      case 'GAME_COMPLETED':
        this.setCollabNotice('Mission complete! See your team review below.', 'success');
        break;
    }
  }

  private setCollabNotice(msg: string, type: 'info' | 'success' | 'neutral'): void {
    this.collabNotice = msg;
    this.collabNoticeType = type;
    if (this.noticeTimer) clearTimeout(this.noticeTimer);
    this.noticeTimer = setTimeout(() => {
      this.collabNotice = '';
      this.cd.detectChanges();
    }, 5000);
  }

  private syncDefaultChoice(): void {
    if (this.roomState?.availableChoices?.length) {
      this.selectedChoiceId = this.roomState.availableChoices[0].choiceId;
    }
  }

  private showError(msg: string): void {
    this.errorMsg = msg;
    this.cd.detectChanges();
    setTimeout(() => {
      this.errorMsg = '';
      this.cd.detectChanges();
    }, 6000);
  }

  private scrollChatToBottom(): void {
    setTimeout(() => {
      const el = document.querySelector('.coop-game-chat-messages');
      if (el) el.scrollTop = el.scrollHeight;
    }, 50);
  }

  ngOnDestroy(): void {
    if (this.noticeTimer) clearTimeout(this.noticeTimer);
    this.destroy$.next();
    this.destroy$.complete();
  }
}
