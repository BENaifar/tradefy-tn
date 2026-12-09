import { ChangeDetectorRef, Component, EventEmitter, Input, OnChanges, OnDestroy, OnInit, Output, SimpleChanges } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Subject, interval, takeUntil } from 'rxjs';
import { TradingRoomService } from '../../../../core/services/trading-room.service';
import { AuthService } from '../../../../core/services/auth.service';
import { CoopSoundService } from '../../../../core/services/coop-sound.service';
import { LearningService } from '../../../../core/services/learning.service';
import { VoiceCopilotService } from '../../../../core/services/voice-copilot.service';
import { WeeklyChallenge } from '../../../../core/models/learning.model';
import {
  CoopChatMessage,
  CoopDuelStateDto,
  CoopLobbyMode,
  CoopPlayerDto,
  CoopRoomState,
  MatchInvitationDto,
  MatchmakingStateDto,
  OpenDuelSummaryDto,
  OpenRoomSummaryDto,
  PlayerRole,
  RoomMode
} from '../../../../core/models/trading-room.model';

export interface CoopScenarioOption {
  code: string;
  name: string;
  description: string;
  difficulty: string;
  asset: string;
  capital: string;
  badgeColor?: string;
}

export const COOP_ALLOWED_SCENARIOS: readonly string[] = [
  'COOP_FLASH_CRASH',
  'SIMULATION_FLASH_CRASH',
  'SIMULATION_RATE_CUT',
  'CHALLENGE_SCENARIO_STRATEGIST'
];

@Component({
  selector: 'app-trading-room-lobby',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './trading-room-lobby.component.html',
  styleUrls: ['./trading-room-lobby.component.scss']
})
export class TradingRoomLobbyComponent implements OnInit, OnChanges, OnDestroy {
  @Input() preferredMode: CoopLobbyMode = 'DUO';
  @Input() preselectedScenario: string | null = null;
  @Output() roomActive = new EventEmitter<CoopRoomState>();
  @Output() duelActive = new EventEmitter<CoopDuelStateDto | null>();
  @Output() backToArena = new EventEmitter<void>();
  @Output() soloRequested = new EventEmitter<void>();
  @Output() challengeSoloRequested = new EventEmitter<WeeklyChallenge>();

  private destroy$ = new Subject<void>();
  private countdownTimer: any = null;

  view: 'menu' | 'create' | 'join' | 'lobby' = 'menu';
  selectedMode: CoopLobbyMode = 'DUO';
  roomState: CoopRoomState | null = null;
  duelState: CoopDuelStateDto | null = null;
  chatMessages: CoopChatMessage[] = [];
  chatInput = '';
  inviteCodeInput = '';
  preferredDuelTeam: 'AUTO' | 'A' | 'B' = 'AUTO';
  selectedScenario = 'COOP_FLASH_CRASH';
  loading = false;
  errorMsg = '';
  infoMsg = '';
  wsConnected = false;
  codeCopied = false;
  currentUserId: number | null = null;

  // Salles ouvertes multijoueurs (Duo 2J, Escouade 4J ou Duels 2v2 réels, aucun bot)
  openRooms: OpenRoomSummaryDto[] = [];
  openDuels: OpenDuelSummaryDto[] = [];
  openRoomsLoading = false;

  // Défis intégrés directement dans la salle de jeu (Solo classé ou Co-op libre)
  challenges: WeeklyChallenge[] = [];
  challengesLoading = false;

  // Briefing Coach IA pré-mission
  lobbyCoachBriefing = '';
  lobbyCoachLoading = false;
  isLobbyCoachSpeaking = false;

  // Matchmaking avec consentement explicite (Mode Duo)
  isAvailableForMatch = false;
  availablePlayersCount = 0;
  outgoingInvitation: MatchInvitationDto | null = null;
  incomingInvitation: MatchInvitationDto | null = null;
  matchmakingLoading = false;

  // Compte à rebours avant lancement (3, 2, 1, GO)
  launchCountdown: number | null = null;
  private launchCountdownInterval: any = null;

  scenarioOptions: CoopScenarioOption[] = [
    {
      code: 'COOP_FLASH_CRASH',
      name: 'Flash Crash Mission — Save your Capital',
      description: 'The EUR/USD market suffers a sudden collapse in liquidity. Analyse the order book and limit your exposure.',
      difficulty: 'Intermediate',
      asset: 'EUR/USD',
      capital: '10 000 €',
      badgeColor: 'amber'
    },
    {
      code: 'SIMULATION_FLASH_CRASH',
      name: 'Advanced Liquidity Crisis',
      description: 'Advanced drawdown management scenario under high volatility.',
      difficulty: 'Advanced',
      asset: 'EUR/USD',
      capital: '10 000 €',
      badgeColor: 'purple'
    }
  ];

  constructor(
    private roomService: TradingRoomService,
    private authService: AuthService,
    private learningService: LearningService,
    private voiceCopilot: VoiceCopilotService,
    public soundService: CoopSoundService,
    private cd: ChangeDetectorRef
  ) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['preferredMode'] && this.preferredMode) {
      this.selectedMode = this.preferredMode;
      this.loadOpenRooms();
    }
    if (changes['preselectedScenario'] && this.preselectedScenario) {
      this.selectedScenario = this.preselectedScenario;
    }
  }

  ngOnInit(): void {
    this.selectedMode = this.preferredMode || 'DUO';
    if (this.preselectedScenario) {
      this.selectedScenario = this.preselectedScenario;
    }

    this.authService.currentUser$.pipe(takeUntil(this.destroy$)).subscribe((u) => {
      this.currentUserId = u?.id ?? null;
    });

    this.voiceCopilot.isSpeaking$.pipe(takeUntil(this.destroy$)).subscribe((speaking) => {
      this.isLobbyCoachSpeaking = speaking;
      this.cd.detectChanges();
    });

    const token = this.authService.getToken();
    if (token) {
      this.roomService.connectUserSocket(token);
    }

    this.loadCatalogScenarios();
    // loadLobbyChallenges() retiré de l'init pour éviter une requête inutile (défis retirés du lobby CO-OP)
    this.loadMatchmakingState();
    this.loadOpenRooms();

    // Polling régulier de l'état matchmaking & salles ouvertes pour synchronisation inter-utilisateurs en direct
    interval(4000).pipe(takeUntil(this.destroy$)).subscribe(() => {
      if (this.view === 'menu' && !this.roomState) {
        this.loadMatchmakingState();
        this.loadOpenRooms();
      }
    });

    this.roomService.getMyDuel().pipe(takeUntil(this.destroy$)).subscribe({
      next: (resp: any) => {
        if (resp?.data) {
          this.handleDuelLoaded(resp.data);
        }
      },
      error: () => {}
    });

    this.roomService.getMyRoom().pipe(takeUntil(this.destroy$)).subscribe({
      next: (resp: any) => {
        if (resp?.data) {
          this.handleRoomLoaded(resp.data);
        }
      },
      error: () => {}
    });

    this.roomService.duelState$.pipe(takeUntil(this.destroy$)).subscribe((duel) => {
      if (!duel) return;
      this.duelState = duel;
      this.duelActive.emit(duel);
      if (duel.status === 'CANCELLED') {
        this.showInfo(duel.finishReason || 'The Duel has been cancelled.');
        this.resetToMenu();
        return;
      }
      if ((duel.status === 'IN_PROGRESS' || duel.status === 'COMPLETED') && (!this.roomState || (this.roomState.status !== 'IN_PROGRESS' && this.roomState.status !== 'COMPLETED'))) {
        this.roomService.getMyRoom().pipe(takeUntil(this.destroy$)).subscribe({
          next: (r: any) => {
            if (r?.data) {
              this.handleRoomLoaded(r.data);
            }
          },
          error: () => {}
        });
      }
      this.cd.detectChanges();
    });

    this.roomService.matchmakingEvents$.pipe(takeUntil(this.destroy$)).subscribe((evt) => {
      switch (evt.eventType) {
        case 'MATCH_INVITATION_RECEIVED':
          this.incomingInvitation = evt.invitation || null;
          this.outgoingInvitation = null;
          this.soundService.play('PARTNER_JOIN');
          this.startCountdownTimer();
          break;
        case 'MATCH_INVITATION_SENT':
          this.outgoingInvitation = evt.invitation || null;
          this.soundService.play('DECISION_PROPOSE');
          this.startCountdownTimer();
          break;
        case 'MATCH_ACCEPTED':
          this.stopCountdownTimer();
          this.incomingInvitation = null;
          this.outgoingInvitation = null;
          this.isAvailableForMatch = false;
          this.soundService.play('MISSION_START');
          if (evt.roomState) {
            this.handleRoomLoaded(evt.roomState);
          }
          break;
        case 'MATCH_DECLINED':
        case 'MATCH_EXPIRED':
        case 'MATCH_CANCELLED':
          this.stopCountdownTimer();
          this.incomingInvitation = null;
          this.outgoingInvitation = null;
          this.soundService.play('DECISION_REJECT');
          this.showInfo(evt.message || 'L\'invitation a pris fin.');
          this.loadMatchmakingState();
          break;
      }
      this.cd.detectChanges();
    });

    this.roomService.roomState$.pipe(takeUntil(this.destroy$)).subscribe((state) => {
      if (!state) return;
      const prevCount = this.roomState?.players?.length ?? ((this.roomState?.player1 ? 1 : 0) + (this.roomState?.player2 ? 1 : 0));
      const nextCount = state.players?.length ?? ((state.player1 ? 1 : 0) + (state.player2 ? 1 : 0));
      this.roomState = state;

      if (nextCount > prevCount) {
        this.soundService.play('PARTNER_JOIN');
      }

      if (state.status === 'IN_PROGRESS' || state.status === 'COMPLETED') {
        this.triggerLaunchCountdown(state);
      }
      this.cd.detectChanges();
    });

    this.roomService.chatMessages$.pipe(takeUntil(this.destroy$)).subscribe((msg) => {
      this.chatMessages.push(msg);
      if (this.chatMessages.length > 80) this.chatMessages.shift();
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
  }

  loadMatchmakingState(): void {
    this.roomService.getMatchmakingState().pipe(takeUntil(this.destroy$)).subscribe({
      next: (resp: any) => {
        if (resp?.data) {
          const s: MatchmakingStateDto = resp.data;
          this.isAvailableForMatch = s.available;
          this.availablePlayersCount = s.availableCount;
          this.outgoingInvitation = s.outgoingInvitation || null;
          this.incomingInvitation = s.incomingInvitation || null;
          if (this.outgoingInvitation || this.incomingInvitation) {
            this.startCountdownTimer();
          }
          this.cd.detectChanges();
        }
      },
      error: () => {}
    });
  }

  toggleAvailability(): void {
    this.matchmakingLoading = true;
    this.errorMsg = '';
    this.infoMsg = '';
    const nextState = !this.isAvailableForMatch;
    this.roomService.setMatchmakingAvailability(nextState).subscribe({
      next: (resp: any) => {
        this.matchmakingLoading = false;
        if (resp?.data) {
          this.isAvailableForMatch = resp.data.available;
          this.availablePlayersCount = resp.data.availableCount;
          if (this.isAvailableForMatch) {
            this.soundService.play('COUNTDOWN_TICK');
            this.showInfo('Status enabled: other students can now see you.');
          } else {
            this.showInfo('Availability turned off.');
          }
        }
        this.cd.detectChanges();
      },
      error: (err: any) => {
        this.matchmakingLoading = false;
        this.showError(err?.error?.message || 'Unable to change your availability.');
      }
    });
  }

  findPartner(): void {
    this.matchmakingLoading = true;
    this.errorMsg = '';
    this.infoMsg = '';
    this.roomService.findMatchmakingPartner(this.selectedScenario).subscribe({
      next: (resp: any) => {
        this.matchmakingLoading = false;
        if (resp?.data) {
          this.outgoingInvitation = resp.data;
          this.soundService.play('DECISION_PROPOSE');
          this.startCountdownTimer();
          this.showInfo(`Invitation sent to ${resp.data.toPseudo}. Waiting for them to accept...`);
        }
        this.cd.detectChanges();
      },
      error: (err: any) => {
        this.matchmakingLoading = false;
        this.soundService.play('DECISION_REJECT');
        this.showError(err?.error?.message || 'No students available right now. Turn on your availability!');
      }
    });
  }

  acceptInvitation(): void {
    if (!this.incomingInvitation) return;
    this.matchmakingLoading = true;
    this.errorMsg = '';
    this.roomService.acceptMatchmakingInvitation(this.incomingInvitation.invitationId).subscribe({
      next: (resp: any) => {
        this.matchmakingLoading = false;
        this.stopCountdownTimer();
        this.incomingInvitation = null;
        this.soundService.play('MISSION_START');
        if (resp?.data) {
          this.handleRoomLoaded(resp.data);
        }
      },
      error: (err: any) => {
        this.matchmakingLoading = false;
        this.stopCountdownTimer();
        this.incomingInvitation = null;
        this.soundService.play('DECISION_REJECT');
        this.showError(err?.error?.message || 'The invitation has expired or is no longer valid.');
      }
    });
  }

  declineInvitation(): void {
    if (!this.incomingInvitation) return;
    this.matchmakingLoading = true;
    this.roomService.declineMatchmakingInvitation(this.incomingInvitation.invitationId).subscribe({
      next: () => {
        this.matchmakingLoading = false;
        this.stopCountdownTimer();
        this.incomingInvitation = null;
        this.soundService.play('DECISION_REJECT');
        this.showInfo('Invitation declined.');
      },
      error: () => {
        this.matchmakingLoading = false;
        this.stopCountdownTimer();
        this.incomingInvitation = null;
      }
    });
  }

  cancelOutgoingInvitation(): void {
    if (!this.outgoingInvitation) return;
    this.matchmakingLoading = true;
    this.roomService.cancelMatchmakingInvitation(this.outgoingInvitation.invitationId).subscribe({
      next: () => {
        this.matchmakingLoading = false;
        this.stopCountdownTimer();
        this.outgoingInvitation = null;
        this.showInfo('Invitation cancelled.');
      },
      error: () => {
        this.matchmakingLoading = false;
        this.stopCountdownTimer();
        this.outgoingInvitation = null;
      }
    });
  }

  private startCountdownTimer(): void {
    this.stopCountdownTimer();
    this.countdownTimer = setInterval(() => {
      let active = false;
      if (this.incomingInvitation && this.incomingInvitation.remainingSeconds > 0) {
        this.incomingInvitation.remainingSeconds--;
        active = true;
        if (this.incomingInvitation.remainingSeconds === 0) {
          this.incomingInvitation = null;
          this.showInfo('The invitation you received has expired.');
        }
      }
      if (this.outgoingInvitation && this.outgoingInvitation.remainingSeconds > 0) {
        this.outgoingInvitation.remainingSeconds--;
        active = true;
        if (this.outgoingInvitation.remainingSeconds === 0) {
          this.outgoingInvitation = null;
          this.showInfo('Your invitation expired without a reply.');
        }
      }
      if (!active) {
        this.stopCountdownTimer();
      }
      this.cd.detectChanges();
    }, 1000);
  }

  private stopCountdownTimer(): void {
    if (this.countdownTimer) {
      clearInterval(this.countdownTimer);
      this.countdownTimer = null;
    }
  }

  private loadCatalogScenarios(): void {
    this.learningService.getScenarios().pipe(takeUntil(this.destroy$)).subscribe({
      next: (resp: any) => {
        const items = resp?.data;
        if (!Array.isArray(items) || items.length === 0) return;
        const existingCodes = new Set(this.scenarioOptions.map(s => s.code));
        const allowedSet = new Set(COOP_ALLOWED_SCENARIOS);
        const extra: CoopScenarioOption[] = items
          .filter((item: any) => item?.code && allowedSet.has(item.code) && !existingCodes.has(item.code))
          .map((item: any) => ({
            code: item.code,
            name: item.title || item.code,
            description: item.description || 'Collaborative real-time simulation scenario.',
            difficulty: item.difficulty === 'BEGINNER' ? 'Beginner' : (item.difficulty === 'ADVANCED' ? 'Advanced' : 'Intermediate'),
            asset: item.primaryAsset || 'EUR/USD',
            capital: `${Number(item.initialCapital || 10000).toLocaleString('en-US')} €`,
            badgeColor: item.difficulty === 'BEGINNER' ? 'green' : (item.difficulty === 'ADVANCED' ? 'purple' : 'amber')
          }));
        if (extra.length > 0) {
          this.scenarioOptions = [...this.scenarioOptions, ...extra];
          this.cd.detectChanges();
        }
      },
      error: () => {}
    });
  }

  setRoomMode(mode: CoopLobbyMode): void {
    if (this.selectedMode === mode) return;
    this.selectedMode = mode;
    this.soundService.play('COUNTDOWN_TICK');
    this.loadOpenRooms();
  }

  loadOpenRooms(): void {
    this.openRoomsLoading = true;
    if (this.selectedMode === 'DUEL') {
      this.roomService.listOpenDuels().pipe(takeUntil(this.destroy$)).subscribe({
        next: (resp: any) => {
          this.openRoomsLoading = false;
          this.openDuels = Array.isArray(resp?.data) ? resp.data : [];
          this.openRooms = [];
          this.cd.detectChanges();
        },
        error: () => {
          this.openRoomsLoading = false;
          this.openDuels = [];
        }
      });
      return;
    }
    this.roomService.listOpenRooms(this.selectedMode).pipe(takeUntil(this.destroy$)).subscribe({
      next: (resp: any) => {
        this.openRoomsLoading = false;
        this.openRooms = Array.isArray(resp?.data) ? resp.data : [];
        this.openDuels = [];
        this.cd.detectChanges();
      },
      error: () => {
        this.openRoomsLoading = false;
        this.openRooms = [];
      }
    });
  }

  joinOpenRoom(inviteCode: string): void {
    this.inviteCodeInput = inviteCode;
    this.joinRoom();
  }

  joinOpenDuel(inviteCode: string, preferredTeam: 'AUTO' | 'A' | 'B' = 'AUTO'): void {
    this.inviteCodeInput = inviteCode;
    this.preferredDuelTeam = preferredTeam;
    this.joinRoom();
  }

  quickJoinOrCreateDuel(): void {
    this.loading = true;
    this.errorMsg = '';
    this.roomService.listOpenDuels().pipe(takeUntil(this.destroy$)).subscribe({
      next: (resp: any) => {
        const list: OpenDuelSummaryDto[] = Array.isArray(resp?.data) ? resp.data : [];
        const available = list.find(d => d.totalPlayers < d.maxPlayers);
        if (available) {
          this.roomService.joinDuel(available.inviteCode, 'AUTO').subscribe({
            next: (joinResp: any) => {
              this.loading = false;
              if (joinResp?.data) {
                this.soundService.play('PARTNER_JOIN');
                this.handleDuelLoaded(joinResp.data);
                this.syncMyRoomAfterDuelAction();
              }
            },
            error: (err: any) => {
              this.loading = false;
              this.showError(err?.error?.message || 'Unable to join the open Duel.');
            }
          });
        } else {
          this.roomService.createDuel(this.selectedScenario).subscribe({
            next: (createResp: any) => {
              this.loading = false;
              if (createResp?.data) {
                this.soundService.play('DECISION_APPROVE');
                this.handleDuelLoaded(createResp.data);
                this.syncMyRoomAfterDuelAction();
              }
            },
            error: (err: any) => {
              this.loading = false;
              this.showError(err?.error?.message || 'Unable to create a Duel.');
            }
          });
        }
      },
      error: () => {
        this.loading = false;
        this.showError('Unable to search for an open Duel.');
      }
    });
  }

  createRoom(): void {
    this.loading = true;
    this.errorMsg = '';
    if (this.selectedMode === 'DUEL') {
      this.roomService.createDuel(this.selectedScenario).subscribe({
        next: (resp: any) => {
          this.loading = false;
          if (resp?.data) {
            this.soundService.play('DECISION_APPROVE');
            this.handleDuelLoaded(resp.data);
            this.syncMyRoomAfterDuelAction();
          }
        },
        error: (err: any) => {
          this.loading = false;
          this.showError(err?.error?.message || 'Error creating the 2v2 Duel.');
        }
      });
      return;
    }
    this.roomService.createRoom(this.selectedScenario, this.selectedMode).subscribe({
      next: (resp: any) => {
        this.loading = false;
        if (resp?.data) {
          this.soundService.play('DECISION_APPROVE');
          this.handleRoomLoaded(resp.data);
        }
      },
      error: (err: any) => {
        this.loading = false;
        this.showError(err?.error?.message || 'Error creating the room.');
      }
    });
  }

  joinRoom(): void {
    const code = this.inviteCodeInput.trim().toUpperCase();
    if (!code) {
      this.showError('Please enter an invitation code.');
      return;
    }
    this.loading = true;
    this.errorMsg = '';
    if (this.selectedMode === 'DUEL') {
      this.roomService.joinDuel(code, this.preferredDuelTeam).subscribe({
        next: (resp: any) => {
          this.loading = false;
          if (resp?.data) {
            this.soundService.play('PARTNER_JOIN');
            this.handleDuelLoaded(resp.data);
            this.syncMyRoomAfterDuelAction();
          }
        },
        error: (err: any) => {
          this.loading = false;
          this.soundService.play('DECISION_REJECT');
          this.showError(err?.error?.message || 'Invalid Duel code or Duel unavailable.');
        }
      });
      return;
    }
    this.roomService.joinRoom(code).subscribe({
      next: (resp: any) => {
        this.loading = false;
        if (resp?.data) {
          this.soundService.play('PARTNER_JOIN');
          this.handleRoomLoaded(resp.data);
        }
      },
      error: (err: any) => {
        this.loading = false;
        this.soundService.play('DECISION_REJECT');
        this.showError(err?.error?.message || 'Invalid code or room unavailable.');
      }
    });
  }

  toggleReady(): void {
    const nextReady = !this.isReady;
    if (this.isDuelLobby) {
      this.roomService.setDuelReady(nextReady).subscribe({
        next: (resp: any) => {
          if (resp?.data) {
            this.handleDuelLoaded(resp.data);
            if (nextReady) {
              this.soundService.play('DECISION_APPROVE');
            }
            this.syncMyRoomAfterDuelAction();
          }
        },
        error: (err) => this.showError(err?.error?.message || 'Unable to change the status.')
      });
      return;
    }
    this.roomService.setReady(nextReady).subscribe({
      next: (resp: any) => {
        if (resp?.data) {
          this.roomState = resp.data;
          if (nextReady) {
            this.soundService.play('DECISION_APPROVE');
          }
          if (resp.data.status === 'IN_PROGRESS') {
            this.triggerLaunchCountdown(resp.data);
          }
        }
      },
      error: (err) => this.showError(err?.error?.message || 'Unable to change the status.')
    });
  }

  startManually(): void {
    this.soundService.play('MISSION_START');
    if (this.isDuelLobby) {
      this.roomService.startDuel().subscribe({
        next: (resp: any) => {
          if (resp?.data) {
            this.handleDuelLoaded(resp.data);
            this.syncMyRoomAfterDuelAction();
          }
        },
        error: (err) => this.showError(err?.error?.message || 'Unable to start the Duel.')
      });
      return;
    }
    this.roomService.startMission().subscribe({
      next: (resp: any) => {
        if (resp?.data && resp.data.status === 'IN_PROGRESS') {
          this.triggerLaunchCountdown(resp.data);
        }
      },
      error: (err) => this.showError(err?.error?.message || 'Unable to start.')
    });
  }

  private triggerLaunchCountdown(state: CoopRoomState): void {
    if (this.launchCountdown !== null) return;
    this.launchCountdown = 3;
    this.soundService.play('COUNTDOWN_TICK');
    this.cd.detectChanges();

    this.launchCountdownInterval = setInterval(() => {
      if (this.launchCountdown! > 1) {
        this.launchCountdown!--;
        this.soundService.play('COUNTDOWN_TICK');
        this.cd.detectChanges();
      } else {
        clearInterval(this.launchCountdownInterval);
        this.launchCountdown = null;
        this.soundService.play('MISSION_START');
        this.roomActive.emit(state);
        this.cd.detectChanges();
      }
    }, 900);
  }

  leaveRoom(): void {
    if (this.launchCountdownInterval) clearInterval(this.launchCountdownInterval);
    if (this.isDuelLobby) {
      this.roomService.leaveDuel().subscribe({
        next: () => this.resetToMenu(),
        error: () => this.resetToMenu()
      });
      return;
    }
    this.roomService.leaveRoom().subscribe({
      next: () => this.resetToMenu(),
      error: () => this.resetToMenu()
    });
  }

  sendChat(): void {
    const content = this.chatInput.trim();
    if (!content) return;
    this.chatInput = '';
    this.roomService.sendChatMessage(content).subscribe({
      error: (err) => this.showError(err?.error?.message || 'Sending error.')
    });
  }

  onChatKeyDown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      this.sendChat();
    }
  }

  copyCode(): void {
    const code = this.isDuelLobby ? this.duelState?.inviteCode : this.roomState?.inviteCode;
    if (!code) return;
    navigator.clipboard.writeText(code).then(() => {
      this.codeCopied = true;
      this.soundService.play('COUNTDOWN_TICK');
      this.cd.detectChanges();
      setTimeout(() => {
        this.codeCopied = false;
        this.cd.detectChanges();
      }, 2000);
    });
  }

  get isDuelLobby(): boolean {
    return !!this.duelState || !!this.roomState?.duelId;
  }

  get roomMode(): RoomMode {
    return this.roomState?.roomMode || 'DUO';
  }

  get maxPlayers(): number {
    if (this.isDuelLobby) return 4;
    return this.roomState?.maxPlayers || (this.roomMode === 'SQUAD' ? 4 : 2);
  }

  get roomPlayersList(): CoopPlayerDto[] {
    if (!this.roomState) return [];
    if (this.roomState.players && this.roomState.players.length > 0) {
      return this.roomState.players;
    }
    return [this.roomState.player1, this.roomState.player2, this.roomState.player3, this.roomState.player4]
      .filter((p): p is CoopPlayerDto => !!p);
  }

  get lobbySeats(): Array<{ seatIndex: number; defaultRole: PlayerRole; player: CoopPlayerDto | null }> {
    const roles: PlayerRole[] = this.maxPlayers === 4
      ? ['TRADER', 'RISK_MANAGER', 'ANALYST', 'STRATEGIST']
      : ['TRADER', 'RISK_MANAGER'];
    const players = this.roomPlayersList;
    return roles.map((role, index) => {
      const seatNumber = index + 1;
      const found = players.find(p => p.seatIndex === seatNumber) || players[index] || null;
      return { seatIndex: seatNumber, defaultRole: role, player: found };
    });
  }

  get myDuelTeam(): 'A' | 'B' | null {
    return (this.duelState?.myTeam as 'A' | 'B' | null) || (this.roomState?.duelTeam as 'A' | 'B' | null) || null;
  }

  duelTeamSeats(team: 'A' | 'B'): Array<{ seatIndex: number; defaultRole: PlayerRole; player: CoopPlayerDto | null }> {
    const roles: PlayerRole[] = ['TRADER', 'RISK_MANAGER'];
    const players = (team === 'A' ? this.duelState?.teamA?.players : this.duelState?.teamB?.players) || [];
    return roles.map((role, index) => {
      const seatNumber = index + 1;
      const found = players.find(p => p.seatIndex === seatNumber) || players[index] || null;
      return { seatIndex: seatNumber, defaultRole: role, player: found };
    });
  }

  get myPlayer(): CoopPlayerDto | null {
    if (!this.roomState || !this.currentUserId) return null;
    return this.roomPlayersList.find(p => p.userId === this.currentUserId) ?? null;
  }

  get myRole(): PlayerRole | null {
    return this.myPlayer?.role ?? null;
  }

  get isReady(): boolean {
    return this.myPlayer?.ready ?? false;
  }

  get allConnected(): boolean {
    if (this.isDuelLobby) {
      return this.playerCount >= 4;
    }
    return this.playerCount >= this.maxPlayers;
  }

  get bothConnected(): boolean {
    return this.allConnected;
  }

  get allReady(): boolean {
    if (this.isDuelLobby) {
      const aPlayers = this.duelState?.teamA?.players || [];
      const bPlayers = this.duelState?.teamB?.players || [];
      return aPlayers.length === 2 && bPlayers.length === 2
        && aPlayers.every(p => p.ready) && bPlayers.every(p => p.ready);
    }
    const players = this.roomPlayersList;
    return this.allConnected && players.length === this.maxPlayers && players.every(p => p.ready);
  }

  get bothReady(): boolean {
    return this.allReady;
  }

  get playerCount(): number {
    if (this.isDuelLobby && this.duelState) {
      return (this.duelState.teamA?.players?.length || 0) + (this.duelState.teamB?.players?.length || 0);
    }
    return this.roomPlayersList.length;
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

  getRoleBadgeLabel(role: string): string {
    switch (role) {
      case 'TRADER': return 'TRADER';
      case 'RISK_MANAGER': return 'RISK MANAGER';
      case 'ANALYST': return 'ANALYSTE';
      case 'STRATEGIST': return 'STRATEGIST';
      default: return role;
    }
  }

  getRoleMission(role: string): string {
    switch (role) {
      case 'TRADER':
        return 'Analyses price action and proposes the team’s tactical order.';
      case 'RISK_MANAGER':
        return 'Controls exposure, requires the Stop-Loss and approves execution.';
      case 'ANALYST':
        return 'Reads technical signals and the order book to publish a live brief.';
      case 'STRATEGIST':
        return 'Sets the maximum exposure plan and endorses order proposals.';
      default:
        return '';
    }
  }

  getRoleStyleKey(role: string): 'trader' | 'rm' | 'analyst' | 'strategist' {
    switch (role) {
      case 'RISK_MANAGER': return 'rm';
      case 'ANALYST': return 'analyst';
      case 'STRATEGIST': return 'strategist';
      default: return 'trader';
    }
  }

  requestLobbyCoachBriefing(): void {
    const scCode = this.roomState?.scenarioCode || this.selectedScenario;
    const sc = this.scenarioOptions.find(s => s.code === scCode);
    this.lobbyCoachLoading = true;
    this.voiceCopilot.askSimulatorCoach({
      action: 'BRIEFING',
      scenarioCode: scCode,
      asset: this.roomState?.asset || sc?.asset || 'EUR/USD',
      currentPrice: this.roomState?.currentPrice || 1.088,
      stepIndex: 1,
      totalSteps: this.roomState?.totalSteps || 3,
      playerRole: this.myRole || 'TRADER',
      situation: `Pre-mission briefing before launch (${this.maxPlayers} players): ${sc?.description || this.roomState?.missionName || scCode}`
    }).subscribe({
      next: (resp) => {
        this.lobbyCoachLoading = false;
        this.lobbyCoachBriefing = resp?.data?.display_text || resp?.data?.spoken_response
          || `Mission ready: coordinate your role (${this.getRoleLabel(this.myRole || 'TRADER')}) with the team before committing capital.`;
        this.cd.detectChanges();
      },
      error: () => {
        this.lobbyCoachLoading = false;
        this.lobbyCoachBriefing = `Coach IA Briefing: check exposure size and Stop-Loss protection from step 1. Each role (${this.maxPlayers}P) brings a key check.`;
        this.cd.detectChanges();
      }
    });
  }

  toggleSpeakLobbyCoach(): void {
    if (!this.lobbyCoachBriefing) return;
    if (this.isLobbyCoachSpeaking) {
      this.voiceCopilot.stopSpeaking();
    } else {
      this.voiceCopilot.speak(this.lobbyCoachBriefing);
    }
  }

  formatTime(iso: string): string {
    if (!iso) return '';
    return new Date(iso).toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' });
  }

  private handleDuelLoaded(duel: CoopDuelStateDto): void {
    this.duelState = duel;
    this.roomService.pushDuelState(duel);
    this.duelActive.emit(duel);
    const token = this.authService.getToken();
    if (token) {
      this.roomService.connectDuel(duel.duelId, duel.myRoomId || this.roomState?.roomId, token);
    }
    if (duel.status !== 'IN_PROGRESS' && duel.status !== 'COMPLETED') {
      this.view = 'lobby';
    }
    this.cd.detectChanges();
  }

  private syncMyRoomAfterDuelAction(): void {
    this.roomService.getMyRoom().pipe(takeUntil(this.destroy$)).subscribe({
      next: (r: any) => {
        if (r?.data) {
          this.handleRoomLoaded(r.data);
        }
      },
      error: () => {}
    });
  }

  private handleRoomLoaded(state: CoopRoomState): void {
    this.roomState = state;
    this.chatMessages = [...(state.recentChat || [])];
    this.roomService.pushRoomState(state);
    const token = this.authService.getToken();
    if (token) {
      if (state.duelId) {
        this.roomService.connectDuel(state.duelId, state.roomId, token);
      } else {
        this.roomService.connect(state.roomId, token);
      }
    }
    if (state.status === 'IN_PROGRESS' || state.status === 'COMPLETED') {
      this.triggerLaunchCountdown(state);
    } else {
      this.view = 'lobby';
    }
    this.cd.detectChanges();
  }

  private resetToMenu(): void {
    this.voiceCopilot.stopSpeaking();
    this.roomService.disconnectRoomOnly();
    this.roomService.disconnectDuelOnly();
    this.roomService.pushRoomState(null);
    this.roomService.pushDuelState(null);
    this.roomState = null;
    this.duelState = null;
    this.duelActive.emit(null);
    this.lobbyCoachBriefing = '';
    this.chatMessages = [];
    this.view = 'menu';
    this.loadCatalogScenarios();
    this.loadMatchmakingState();
    this.loadOpenRooms();
    this.cd.detectChanges();
  }

  private showError(msg: string): void {
    this.errorMsg = msg;
    this.cd.detectChanges();
    setTimeout(() => {
      this.errorMsg = '';
      this.cd.detectChanges();
    }, 5000);
  }

  private showInfo(msg: string): void {
    this.infoMsg = msg;
    this.cd.detectChanges();
    setTimeout(() => {
      this.infoMsg = '';
      this.cd.detectChanges();
    }, 5000);
  }

  private scrollChatToBottom(): void {
    setTimeout(() => {
      const el = document.querySelector('.coop-lobby-chat-messages');
      if (el) el.scrollTop = el.scrollHeight;
    }, 50);
  }

  loadLobbyChallenges(): void {
    this.challengesLoading = true;
    this.learningService.getChallenges().pipe(takeUntil(this.destroy$)).subscribe({
      next: (res) => {
        this.challengesLoading = false;
        if (res?.success && Array.isArray(res.data)) {
          this.challenges = res.data;
        }
      },
      error: () => {
        this.challengesLoading = false;
      }
    });
  }

  launchChallengeInCoop(challenge: WeeklyChallenge): void {
    if (challenge.targetScenarioCode) {
      this.selectedScenario = challenge.targetScenarioCode;
      if (!this.scenarioOptions.some(s => s.code === challenge.targetScenarioCode)) {
        this.scenarioOptions = [
          {
            code: challenge.targetScenarioCode,
            name: challenge.title,
            description: challenge.objectiveSummary || challenge.description,
            difficulty: challenge.difficulty || 'Challenge',
            asset: 'MARKET',
            capital: '10 000 €',
            badgeColor: 'amber'
          },
          ...this.scenarioOptions
        ];
      }
    }
    this.view = 'create';
  }

  launchChallengeSolo(challenge: WeeklyChallenge): void {
    this.challengeSoloRequested.emit(challenge);
  }

  ngOnDestroy(): void {
    this.voiceCopilot.stopSpeaking();
    if (this.launchCountdownInterval) clearInterval(this.launchCountdownInterval);
    this.stopCountdownTimer();
    this.destroy$.next();
    this.destroy$.complete();
  }
}
