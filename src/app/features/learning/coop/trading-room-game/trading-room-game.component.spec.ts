import { ComponentFixture, TestBed } from '@angular/core/testing';
import { BehaviorSubject, of, Subject } from 'rxjs';
import { TradingRoomGameComponent } from './trading-room-game.component';
import { TradingRoomService } from '../../../../core/services/trading-room.service';
import { VoiceCopilotService } from '../../../../core/services/voice-copilot.service';
import { CoopSoundService } from '../../../../core/services/coop-sound.service';
import { CoopChatMessage, CoopDuelStateDto, CoopRoomState, PlayerRole } from '../../../../core/models/trading-room.model';

function buildRoomState(roleOverrides?: { role?: PlayerRole; pendingStatus?: 'PROPOSED' | 'REJECTED'; mode?: 'DUO' | 'SQUAD' }): CoopRoomState {
  const mode = roleOverrides?.mode ?? 'DUO';
  const myRole: PlayerRole = roleOverrides?.role ?? 'TRADER';
  const partnerRole: PlayerRole = myRole === 'TRADER' ? 'RISK_MANAGER' : 'TRADER';
  const players = mode === 'SQUAD'
    ? [
        { userId: 1, pseudo: 'Moi', role: myRole, ready: true, connected: true },
        { userId: 2, pseudo: 'Binome', role: partnerRole, ready: true, connected: true },
        { userId: 3, pseudo: 'Sara', role: 'ANALYST' as PlayerRole, ready: true, connected: true },
        { userId: 4, pseudo: 'Karim', role: 'STRATEGIST' as PlayerRole, ready: true, connected: true }
      ]
    : [
        { userId: 1, pseudo: 'Moi', role: myRole, ready: true, connected: true },
        { userId: 2, pseudo: 'Binome', role: partnerRole, ready: true, connected: true }
      ];

  return {
    eventType: 'GAME_STARTED',
    roomId: 'room-1',
    inviteCode: 'TRD-42',
    roomMode: mode,
    maxPlayers: mode === 'SQUAD' ? 4 : 2,
    connectedCount: players.length,
    status: 'IN_PROGRESS',
    scenarioCode: 'SIMULATION_FLASH_CRASH',
    missionName: 'Crise Liquidité EUR/USD',
    asset: 'EUR/USD',
    seed: 77,
    initialCapital: 10000,
    teamCapital: 10000,
    currentStep: 1,
    totalSteps: 3,
    currentPrice: 1.085,
    recentPrices: [1.087, 1.086, 1.085],
    currentStepSituation: 'Alerte liquidité : EUR/USD baisse fortement. Analysez le risque avant de décider. Spread élargi sur le carnet.',
    currentDrawdownPercent: 1.2,
    availableChoices: [
      { choiceId: 'C1', label: 'Achat 10% avec Stop-Loss sous S1', action: 'BUY_PERCENT', capitalPercent: 10, stopLoss: true },
      { choiceId: 'C2', label: 'Attendre confirmation volume', action: 'HOLD', capitalPercent: 0, stopLoss: false }
    ],
    players,
    pendingDecision: roleOverrides?.pendingStatus
      ? {
          proposedByUserId: 2,
          proposedByPseudo: 'Binome',
          choiceId: 'C1',
          label: 'Achat 10% avec Stop-Loss sous S1',
          action: 'BUY_PERCENT',
          capitalPercent: 10,
          stopLoss: true,
          rationale: 'Rebond support S1',
          status: roleOverrides.pendingStatus,
          rejectionReason: roleOverrides.pendingStatus === 'REJECTED' ? 'Stop-Loss trop large' : undefined,
          proposedAt: new Date().toISOString()
        }
      : null,
    decisionHistory: [],
    recentChat: [],
    timestamp: new Date().toISOString()
  };
}

describe('TradingRoomGameComponent (Trading Workspace CO-OP)', () => {
  let roomState$: BehaviorSubject<CoopRoomState | null>;
  let duelState$: BehaviorSubject<CoopDuelStateDto | null>;
  let chatMessages$: Subject<CoopChatMessage>;
  let connected$: BehaviorSubject<boolean>;
  let error$: Subject<string>;

  beforeEach(async () => {
    roomState$ = new BehaviorSubject<CoopRoomState | null>(null);
    duelState$ = new BehaviorSubject<CoopDuelStateDto | null>(null);
    chatMessages$ = new Subject<CoopChatMessage>();
    connected$ = new BehaviorSubject<boolean>(true);
    error$ = new Subject<string>();

    await TestBed.configureTestingModule({
      imports: [TradingRoomGameComponent],
      providers: [
        {
          provide: TradingRoomService,
          useValue: {
            roomState$: roomState$.asObservable(),
            duelState$: duelState$.asObservable(),
            chatMessages$: chatMessages$.asObservable(),
            connected$: connected$.asObservable(),
            error$: error$.asObservable(),
            proposeDecision: () => of({ data: buildRoomState({ pendingStatus: 'PROPOSED' }) }),
            approveDecision: () => of({ data: buildRoomState() }),
            rejectDecision: () => of({ data: buildRoomState({ pendingStatus: 'REJECTED' }) }),
            closeActivePosition: () => of({ data: buildRoomState() }),
            submitAnalystBrief: () => of({ data: buildRoomState() }),
            submitStrategistPlan: () => of({ data: buildRoomState() }),
            endorseDecision: () => of({ data: buildRoomState() }),
            getMyDuel: () => of({ data: null }),
            leaveDuel: () => of({}),
            pushDuelState: () => {},
            sendChatMessage: () => of({}),
            leaveRoom: () => of({}),
            disconnectWs: () => {},
            pushRoomState: () => {}
          }
        },
        {
          provide: VoiceCopilotService,
          useValue: {
            isSpeaking$: of(false),
            askSimulatorCoach: () => of({ data: { display_text: 'Surveillez S1 et limitez le risque à 1%.', is_demo_mode: true } }),
            speak: () => {},
            stopSpeaking: () => {}
          }
        },
        {
          provide: CoopSoundService,
          useValue: { isEnabled: true, toggleSound: () => {}, play: () => {} }
        }
      ]
    }).compileComponents();
  });

  function createGame(state: CoopRoomState, userId = 1): ComponentFixture<TradingRoomGameComponent> {
    const fixture = TestBed.createComponent(TradingRoomGameComponent);
    fixture.componentInstance.initialState = state;
    fixture.componentInstance.currentUserId = userId;
    fixture.detectChanges();
    return fixture;
  }

  it('affiche le HUD compact, l\'alerte 1 ligne, le graphique compact et garde l\'action Trader sous Coach/Chat', () => {
    const fixture = createGame(buildRoomState({ role: 'TRADER' }));
    const el: HTMLElement = fixture.nativeElement;

    expect(el.querySelector('.hud-compact-bar')).toBeTruthy();
    expect(el.querySelector('.mission-alert-strip .alert-text')?.textContent).toContain('Alerte liquidité');
    expect(el.querySelector('app-trading-chart')).toBeTruthy();
    expect(el.querySelector('.compact-bar')?.textContent).toContain("Outils d'analyse");
    expect(el.querySelector('.compact-bar')?.textContent).toContain('Essentiel');
    expect(el.querySelector('.compact-bar')?.textContent).toContain('Analyse');
    expect(el.querySelector('.compact-bar')?.textContent).toContain('Pro');

    // Bascule sur Coach IA -> le dock d'action Trader reste immédiatement accessible
    fixture.componentInstance.setSideTab('coach');
    fixture.detectChanges();
    expect(el.querySelector('.coach-pane')).toBeTruthy();
    expect(el.querySelector('.pinned-role-dock .pinned-trader-bar')).toBeTruthy();
  });

  it('affiche le panneau Risk Manager compact sans proposition, puis Approuver/Refuser dès réception même sur Chat CO-OP', () => {
    const fixtureWait = createGame(buildRoomState({ role: 'RISK_MANAGER' }));
    expect(fixtureWait.nativeElement.querySelector('.compact-wait-card')?.textContent).toContain('En attente');

    const fixtureProp = createGame(buildRoomState({ role: 'RISK_MANAGER', pendingStatus: 'PROPOSED' }));
    fixtureProp.componentInstance.setSideTab('chat');
    fixtureProp.detectChanges();

    const text = fixtureProp.nativeElement.textContent || '';
    expect(text).toContain('Chat CO-OP');
    expect(fixtureProp.nativeElement.querySelector('.pinned-rm-bar .btn-approve-gaming')).toBeTruthy();
    expect(fixtureProp.nativeElement.querySelector('.pinned-rm-bar .btn-reject-gaming')).toBeTruthy();
  });

  it('compte les messages non lus dans Chat CO-OP, propose des raccourcis rapides et traduit les événements système', () => {
    const fixture = createGame(buildRoomState({ role: 'TRADER' }));
    chatMessages$.next({ senderUserId: 2, senderPseudo: 'Binome', content: 'Attends S1', sentAt: new Date().toISOString(), systemMessage: false });
    chatMessages$.next({ senderUserId: null, senderPseudo: 'Système', content: 'Proposition BUY_PERCENT (50.00% capital)', sentAt: new Date().toISOString(), systemMessage: true });
    fixture.detectChanges();

    expect(fixture.componentInstance.unreadChatCount).toBe(1);
    expect(fixture.componentInstance.formatSystemEvent('BUY_PERCENT (50.00% capital)')).toBe('Achat (50% capital)');
    fixture.componentInstance.setSideTab('chat');
    fixture.detectChanges();

    expect(fixture.componentInstance.unreadChatCount).toBe(0);
    expect(fixture.nativeElement.querySelector('.system-events-toggle')?.textContent).toContain('Activité de la salle (1)');
    expect(fixture.nativeElement.querySelector('.coop-game-chat-messages')?.textContent).toContain('Attends S1');
  });

  it('conserve les rôles Escouade Analyste et Stratège', () => {
    const analystFix = createGame(buildRoomState({ role: 'ANALYST', mode: 'SQUAD' }));
    expect(analystFix.nativeElement.textContent).toContain('ANALYSTE MARCHÉ');

    const stratFix = createGame(buildRoomState({ role: 'STRATEGIST', mode: 'SQUAD' }));
    expect(stratFix.nativeElement.textContent).toContain('STRATÈGE EXPOSITION');
  });

  it('Lot 1 Trader : calcule capital engagé vs risqué, valide SL/TP et conserve Choix guidés', () => {
    const fixture = createGame(buildRoomState({ role: 'TRADER' }));
    const comp = fixture.componentInstance;

    comp.setFreeAction('BUY_PERCENT');
    comp.freeCapitalPercent = 20;
    comp.freeStopLossPrice = 1.075;
    comp.freeTakeProfitPrice = 1.105;
    fixture.detectChanges();

    const prev = comp.freeStrategyPreview;
    expect(prev.validationError).toBeNull();
    expect(prev.exposedEur).toBeCloseTo(2000, 1);
    expect(prev.potentialLossEur).not.toBeNull();
    expect(prev.riskPercentOfCapital).toBeLessThan(20);
    expect(prev.riskRewardRatio).toBeCloseTo(1.95, 1);

    const previewText = fixture.nativeElement.querySelector('.risk-preview-box')?.textContent || '';
    expect(previewText).toContain('20%');
    expect(previewText).toContain('1 : 1.95');

    // SL au-dessus de l'entrée en BUY_PERCENT -> invalide
    comp.freeStopLossPrice = 1.095;
    fixture.detectChanges();
    expect(comp.freeStrategyPreview.validationError).toBeTruthy();
    expect(comp.canSubmitTraderDecision).toBeFalse();

    // HOLD sans SL/TP -> autorisé
    comp.setFreeAction('HOLD');
    fixture.detectChanges();
    expect(comp.freeStrategyPreview.validationError).toBeNull();
    expect(comp.canSubmitTraderDecision).toBeTrue();

    // Bascule Choix guidés -> les choix scénarisés restent présents
    comp.strategyMode = 'guided';
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.choices-list-gaming')).toBeTruthy();
  });

  it('Lot 1 Risk Manager : affiche métriques complètes, violations et bouton Corriger', () => {
    const state = buildRoomState({ role: 'RISK_MANAGER', pendingStatus: 'PROPOSED' });
    state.pendingDecision = {
      ...state.pendingDecision!,
      referencePrice: 1.085,
      positionUnits: 2308.4,
      unitLabel: 'EUR',
      exposedCapitalEur: 2500,
      capitalPercent: 25,
      stopLoss: true,
      stopLossPrice: 1.065,
      takeProfitPrice: 1.125,
      potentialLossEur: 42.44,
      riskPercentOfCapital: 0.42,
      riskRewardRatio: 2.0,
      currencyNote: 'EUR/USD converti via taux spot 1.0850',
      riskViolations: ['Exposition 25% supérieure au plafond conseillé (20%)']
    };

    const fixture = createGame(state);
    const el: HTMLElement = fixture.nativeElement;
    const text = el.textContent || '';

    expect(text).toContain('25%');
    expect(text).toContain('1.065');
    expect(text).toContain('1.125');
    expect(text).toContain('0.42%');
    expect(text).toContain('1 : 2.00');
    expect(el.querySelector('.pr-violations-box')?.textContent).toContain('Exposition 25%');
    expect(el.querySelector('.btn-correct-gaming')).toBeTruthy();
  });

  it('Lot 2 Surveillance live : affiche la position ouverte, PnL latent, ticks, Entrée/SL/TP et clôture manuelle', () => {
    const state = buildRoomState({ role: 'TRADER' });
    state.eventType = 'POSITION_OPENED';
    state.liveTickIndex = 4;
    state.stepTickCount = 4;
    state.maxTicksPerStep = 15;
    state.currentPrice = 1.091;
    state.recentPrices = [1.087, 1.088, 1.0895, 1.091];
    state.activePosition = {
      positionId: 'POS-1-TEST',
      stepIndex: 1,
      label: 'Achat libre 20% • SL 1.0810 • TP 1.0980',
      action: 'BUY_PERCENT',
      capitalPercent: 20,
      exposedCapitalEur: 2000,
      positionUnits: 2000,
      unitLabel: 'EUR',
      entryPrice: 1.088,
      entryTickIndex: 1,
      stopLossPrice: 1.081,
      takeProfitPrice: 1.098,
      currentPrice: 1.091,
      unrealizedPnlEur: 5.5,
      status: 'OPEN',
      openedAt: new Date().toISOString()
    };

    const fixture = createGame(state);
    const comp = fixture.componentInstance;
    const el: HTMLElement = fixture.nativeElement;

    expect(comp.hasOpenPosition).toBeTrue();
    expect(comp.chartEntryPrice).toBe(1.088);
    expect(comp.chartStopLossPrice).toBe(1.081);
    expect(comp.coopChartLevels[0].price).toBe(1.098);

    const liveCard = el.querySelector('.live-position-card');
    expect(liveCard).toBeTruthy();
    expect(liveCard?.textContent).toContain('Tick 4/15');
    expect(liveCard?.textContent).toContain('+5.50 €');
    expect(el.querySelector('.btn-close-market')).toBeTruthy();

    // Bascule sur Chat -> le dock persistent garde la position ouverte & bouton Clôturer visibles
    comp.setSideTab('chat');
    fixture.detectChanges();
    expect(el.querySelector('.pinned-live-pos .btn-close-market')).toBeTruthy();
  });

  it('Lot 2 Expiration : affiche la bannière lorsque la proposition expire sur évolution du marché', () => {
    const state = buildRoomState({ role: 'TRADER' });
    const fixture = createGame(state);

    const expiredState = buildRoomState({ role: 'TRADER', pendingStatus: 'PROPOSED' });
    expiredState.eventType = 'PROPOSAL_EXPIRED';
    expiredState.pendingDecision = {
      ...expiredState.pendingDecision!,
      status: 'APPROVED' as any,
      rejectionReason: 'Proposition expirée : le cours a dérivé de plus de 0,35%.'
    };
    roomState$.next({ ...expiredState, pendingDecision: { ...expiredState.pendingDecision!, rejectionReason: 'Proposition expirée : le cours a dérivé de plus de 0,35%.' } });
    // Simuler nettoyage pendingDecision juste après diffusion
    const cleared = buildRoomState({ role: 'TRADER' });
    cleared.eventType = 'PROPOSAL_EXPIRED';
    cleared.pendingDecision = null;
    roomState$.next(cleared);
    fixture.detectChanges();

    expect(fixture.componentInstance.expiredReasonNotice).toContain('Proposition expirée');
    expect(fixture.nativeElement.querySelector('.rejection-notice-gaming.expired')).toBeTruthy();
  });

  it('Lot 3 Duel 2v2 : force la Stratégie libre, masque Choix guidés et affiche le bandeau Duel confidentiel + podium temporaire', () => {
    const state = buildRoomState({ role: 'TRADER' });
    state.duelId = 'DUEL-TEST';
    state.duelTeam = 'A';

    const duel: CoopDuelStateDto = {
      eventType: 'DUEL_TICK',
      duelId: 'DUEL-TEST',
      inviteCode: 'DUEL42',
      status: 'IN_PROGRESS',
      scenarioCode: 'COOP_FLASH_CRASH',
      missionName: 'Mission Flash Crash',
      asset: 'EUR/USD',
      sharedSeed: 1234,
      initialCapital: 10000,
      duelTickIndex: 7,
      currentPrice: 1.084,
      recentPrices: [1.087, 1.084],
      myTeam: 'A',
      myRoomId: 'room-1',
      teamA: {
        teamCode: 'A',
        teamLabel: 'Équipe A',
        players: state.players || [],
        readyCount: 2,
        maxPlayers: 2,
        roomStatus: 'IN_PROGRESS',
        currentStep: 1,
        totalSteps: 3,
        teamCapital: 10120,
        currentDrawdownPercent: 0,
        hasOpenPosition: true,
        completedDecisionsCount: 0
      },
      teamB: {
        teamCode: 'B',
        teamLabel: 'Équipe B',
        players: [],
        readyCount: 2,
        maxPlayers: 2,
        roomStatus: 'IN_PROGRESS',
        currentStep: 2,
        totalSteps: 3,
        teamCapital: 9950,
        currentDrawdownPercent: 0.5,
        hasOpenPosition: false,
        completedDecisionsCount: 1
      },
      ephemeralRankingNotice: 'Classement Duel temporaire en mémoire — non persisté en base SQL.',
      timestamp: new Date().toISOString()
    };

    const fixture = TestBed.createComponent(TradingRoomGameComponent);
    fixture.componentInstance.initialState = state;
    fixture.componentInstance.duelState = duel;
    fixture.componentInstance.currentUserId = 1;
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent || '';
    expect(fixture.componentInstance.isDuelMode).toBeTrue();
    expect(fixture.componentInstance.strategyMode).toBe('free');
    expect(text).toContain('Ordres adverses confidentiels');
    expect(text).toContain('Tick #7');
    expect(text).toContain('Duel classé : stratégie libre obligatoire');
    expect(text).not.toContain('Choix guidés');

    // Simulation fin de Duel COMPLETED
    state.status = 'COMPLETED';
    state.scoringSummary = {
      disciplineScore: 90,
      riskManagementScore: 85,
      pnlScore: 65,
      finalScore: 81.5,
      profitLoss: 120,
      returnPercent: 1.2,
      maxDrawdownPercent: 0.5,
      passed: true,
      scoringFormula: '40% Discipline + 30% Risk + 30% PnL',
      penaltiesApplied: [],
      whatWentWell: ['Discipline respectée'],
      mistakesMade: [],
      whyExplanation: 'Bonne gestion du risque.',
      howToImprove: []
    };
    duel.status = 'COMPLETED';
    duel.winnerTeam = 'TEAM_A';
    duel.teamA.duelAdjustedScore = 81.5;
    duel.teamB.duelAdjustedScore = 62.0;
    duel.teamB.passivityPenalty = -15.0;
    roomState$.next({ ...state });
    duelState$.next({ ...duel });
    fixture.detectChanges();

    const finalText = fixture.nativeElement.textContent || '';
    expect(finalText).toContain('VICTOIRE — ÉQUIPE A');
    expect(finalText).toContain('Classement Duel temporaire en mémoire — non persisté en base SQL.');
    expect(finalText).toContain('-15.00 pts');
  });
});
