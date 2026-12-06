import { Injectable, OnDestroy } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { BehaviorSubject, Observable, Subject } from 'rxjs';
import { Client, IMessage, StompSubscription } from '@stomp/stompjs';
import { environment } from '../../../environments/environment';
import { ApiResponse } from '../models/learning.model';
import {
  AnalystBriefDto,
  CoopChatMessage,
  CoopDuelStateDto,
  CoopRoomState,
  MatchmakingStateDto,
  MatchmakingWsEventDto,
  OpenDuelSummaryDto,
  OpenRoomSummaryDto,
  ProposeFreeStrategyPayload,
  RoomMode,
  StrategistPlanDto
} from '../models/trading-room.model';

@Injectable({
  providedIn: 'root'
})
export class TradingRoomService implements OnDestroy {
  private readonly apiUrl = `${environment.apiUrl}/learning/coop/rooms`;
  private readonly duelUrl = `${environment.apiUrl}/learning/coop/duels`;
  private readonly matchmakingUrl = `${environment.apiUrl}/learning/coop/matchmaking`;
  private stompClient: Client | null = null;
  private roomSubscriptions: StompSubscription[] = [];
  private duelSubscription: StompSubscription | null = null;
  private matchmakingSub: StompSubscription | null = null;
  private currentRoomId: string | null = null;
  private currentDuelId: string | null = null;

  private roomStateSubject = new BehaviorSubject<CoopRoomState | null>(null);
  public roomState$ = this.roomStateSubject.asObservable();

  private duelStateSubject = new BehaviorSubject<CoopDuelStateDto | null>(null);
  public duelState$ = this.duelStateSubject.asObservable();

  private chatMessagesSubject = new Subject<CoopChatMessage>();
  public chatMessages$ = this.chatMessagesSubject.asObservable();

  private matchmakingEventsSubject = new Subject<MatchmakingWsEventDto>();
  public matchmakingEvents$ = this.matchmakingEventsSubject.asObservable();

  private connectedSubject = new BehaviorSubject<boolean>(false);
  public connected$ = this.connectedSubject.asObservable();

  private errorSubject = new Subject<string>();
  public error$ = this.errorSubject.asObservable();

  constructor(private http: HttpClient) {}

  // ==================== REST ROOMS ====================

  createRoom(scenarioCode: string, roomMode: RoomMode = 'DUO'): Observable<ApiResponse<CoopRoomState>> {
    return this.http.post<ApiResponse<CoopRoomState>>(this.apiUrl, { scenarioCode, roomMode });
  }

  listOpenRooms(mode?: RoomMode): Observable<ApiResponse<OpenRoomSummaryDto[]>> {
    const query = mode ? `?mode=${mode}` : '';
    return this.http.get<ApiResponse<OpenRoomSummaryDto[]>>(`${this.apiUrl}/open${query}`);
  }

  joinRoom(inviteCode: string): Observable<ApiResponse<CoopRoomState>> {
    return this.http.post<ApiResponse<CoopRoomState>>(`${this.apiUrl}/join`, { inviteCode });
  }

  getMyRoom(): Observable<ApiResponse<CoopRoomState | null>> {
    return this.http.get<ApiResponse<CoopRoomState | null>>(`${this.apiUrl}/me`);
  }

  setReady(ready = true): Observable<ApiResponse<CoopRoomState>> {
    return this.http.post<ApiResponse<CoopRoomState>>(`${this.apiUrl}/me/ready`, { ready });
  }

  startMission(): Observable<ApiResponse<CoopRoomState>> {
    return this.http.post<ApiResponse<CoopRoomState>>(`${this.apiUrl}/me/start`, {});
  }

  leaveRoom(): Observable<ApiResponse<void>> {
    return this.http.post<ApiResponse<void>>(`${this.apiUrl}/me/leave`, {});
  }

  proposeDecision(choiceOrPayload: string | ProposeFreeStrategyPayload, rationale = ''): Observable<ApiResponse<CoopRoomState>> {
    const body = typeof choiceOrPayload === 'string'
      ? { choiceId: choiceOrPayload, rationale }
      : choiceOrPayload;
    return this.http.post<ApiResponse<CoopRoomState>>(`${this.apiUrl}/me/decision/propose`, body);
  }

  approveDecision(comment?: string): Observable<ApiResponse<CoopRoomState>> {
    return this.http.post<ApiResponse<CoopRoomState>>(`${this.apiUrl}/me/decision/approve`, {
      comment: comment || ''
    });
  }

  rejectDecision(reason: string): Observable<ApiResponse<CoopRoomState>> {
    return this.http.post<ApiResponse<CoopRoomState>>(`${this.apiUrl}/me/decision/reject`, {
      reason
    });
  }

  closeActivePosition(): Observable<ApiResponse<CoopRoomState>> {
    return this.http.post<ApiResponse<CoopRoomState>>(`${this.apiUrl}/me/position/close`, {});
  }

  submitAnalystBrief(marketSignal: string, recommendedBias: string, note: string): Observable<ApiResponse<CoopRoomState>> {
    return this.http.post<ApiResponse<CoopRoomState>>(`${this.apiUrl}/me/analyst-brief`, {
      marketSignal,
      recommendedBias,
      note
    });
  }

  submitStrategistPlan(maxExposurePercent: number, stopLossRequired: boolean, strategyNote: string): Observable<ApiResponse<CoopRoomState>> {
    return this.http.post<ApiResponse<CoopRoomState>>(`${this.apiUrl}/me/strategist-plan`, {
      maxExposurePercent,
      stopLossRequired,
      strategyNote
    });
  }

  endorseDecision(endorsed: boolean, comment?: string): Observable<ApiResponse<CoopRoomState>> {
    return this.http.post<ApiResponse<CoopRoomState>>(`${this.apiUrl}/me/decision/endorse`, {
      endorsed,
      comment: comment || ''
    });
  }

  sendChatMessage(content: string): Observable<ApiResponse<CoopChatMessage>> {
    return this.http.post<ApiResponse<CoopChatMessage>>(`${this.apiUrl}/me/chat`, { content });
  }

  // ==================== REST DUEL 2V2 ====================

  createDuel(scenarioCode: string): Observable<ApiResponse<CoopDuelStateDto>> {
    return this.http.post<ApiResponse<CoopDuelStateDto>>(this.duelUrl, { scenarioCode });
  }

  listOpenDuels(): Observable<ApiResponse<OpenDuelSummaryDto[]>> {
    return this.http.get<ApiResponse<OpenDuelSummaryDto[]>>(`${this.duelUrl}/open`);
  }

  joinDuel(inviteCode: string, preferredTeam: 'A' | 'B' | 'AUTO' = 'AUTO'): Observable<ApiResponse<CoopDuelStateDto>> {
    return this.http.post<ApiResponse<CoopDuelStateDto>>(`${this.duelUrl}/join`, { inviteCode, preferredTeam });
  }

  getMyDuel(): Observable<ApiResponse<CoopDuelStateDto | null>> {
    return this.http.get<ApiResponse<CoopDuelStateDto | null>>(`${this.duelUrl}/me`);
  }

  setDuelReady(ready = true): Observable<ApiResponse<CoopDuelStateDto>> {
    return this.http.post<ApiResponse<CoopDuelStateDto>>(`${this.duelUrl}/me/ready`, { ready });
  }

  startDuel(): Observable<ApiResponse<CoopDuelStateDto>> {
    return this.http.post<ApiResponse<CoopDuelStateDto>>(`${this.duelUrl}/me/start`, {});
  }

  leaveDuel(): Observable<ApiResponse<void>> {
    return this.http.post<ApiResponse<void>>(`${this.duelUrl}/me/leave`, {});
  }

  // ==================== REST MATCHMAKING ====================

  getMatchmakingState(): Observable<ApiResponse<MatchmakingStateDto>> {
    return this.http.get<ApiResponse<MatchmakingStateDto>>(`${this.matchmakingUrl}/state`);
  }

  setMatchmakingAvailability(available: boolean): Observable<ApiResponse<MatchmakingStateDto>> {
    return this.http.post<ApiResponse<MatchmakingStateDto>>(`${this.matchmakingUrl}/availability`, { available });
  }

  findMatchmakingPartner(scenarioCode: string): Observable<ApiResponse<MatchmakingStateDto>> {
    return this.http.post<ApiResponse<MatchmakingStateDto>>(`${this.matchmakingUrl}/find`, { scenarioCode });
  }

  acceptMatchmakingInvitation(invitationId: string): Observable<ApiResponse<CoopRoomState>> {
    return this.http.post<ApiResponse<CoopRoomState>>(`${this.matchmakingUrl}/invitations/${invitationId}/accept`, {});
  }

  declineMatchmakingInvitation(invitationId: string): Observable<ApiResponse<MatchmakingStateDto>> {
    return this.http.post<ApiResponse<MatchmakingStateDto>>(`${this.matchmakingUrl}/invitations/${invitationId}/decline`, {});
  }

  cancelMatchmakingInvitation(invitationId: string): Observable<ApiResponse<MatchmakingStateDto>> {
    return this.http.post<ApiResponse<MatchmakingStateDto>>(`${this.matchmakingUrl}/invitations/${invitationId}/cancel`, {});
  }

  // ==================== WEBSOCKET / STOMP ====================

  connectUserSocket(jwtToken: string): void {
    if (this.stompClient?.active) {
      return;
    }
    this.ensureStompClient(jwtToken);
  }

  connect(roomId: string, jwtToken: string): void {
    this.currentRoomId = roomId;
    if (this.stompClient?.connected) {
      this.subscribeToRoom(roomId);
      return;
    }
    this.ensureStompClient(jwtToken);
  }

  connectDuel(duelId: string, roomId: string | null | undefined, jwtToken: string): void {
    this.currentDuelId = duelId;
    if (roomId) {
      this.currentRoomId = roomId;
    }
    if (this.stompClient?.connected) {
      this.subscribeToDuel(duelId);
      if (roomId) {
        this.subscribeToRoom(roomId);
      }
      return;
    }
    this.ensureStompClient(jwtToken);
  }

  private ensureStompClient(jwtToken: string): void {
    if (this.stompClient?.active) {
      return;
    }
    const wsUrl = this.buildWebSocketUrl();

    this.stompClient = new Client({
      brokerURL: wsUrl,
      connectHeaders: {
        Authorization: `Bearer ${jwtToken}`
      },
      reconnectDelay: 4000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        this.connectedSubject.next(true);
        this.subscribeToUserMatchmaking();
        if (this.currentRoomId) {
          this.subscribeToRoom(this.currentRoomId);
        }
        if (this.currentDuelId) {
          this.subscribeToDuel(this.currentDuelId);
        }
      },
      onDisconnect: () => {
        this.connectedSubject.next(false);
      },
      onWebSocketClose: () => {
        this.connectedSubject.next(false);
      },
      onStompError: (frame) => {
        this.connectedSubject.next(false);
        const raw = frame.headers['message'] || '';
        const msg = raw.includes('ExecutorSubscribableChannel') || raw.includes('clientInboundChannel')
          ? 'Synchronisation temps réel interrompue. Reconnexion automatique...'
          : (raw || 'Erreur WebSocket STOMP.');
        this.errorSubject.next(msg);
      }
    });

    this.stompClient.activate();
  }

  private subscribeToUserMatchmaking(): void {
    if (!this.stompClient) return;
    if (this.matchmakingSub) {
      try {
        this.matchmakingSub.unsubscribe();
      } catch {
        // ignore
      }
    }
    this.matchmakingSub = this.stompClient.subscribe('/user/queue/coop-matchmaking', (msg: IMessage) => {
      try {
        const evt: MatchmakingWsEventDto = JSON.parse(msg.body);
        this.matchmakingEventsSubject.next(evt);
      } catch {
        // ignore
      }
    });
  }

  private subscribeToRoom(roomId: string): void {
    if (!this.stompClient) return;
    this.clearRoomSubscriptions();

    const roomSub = this.stompClient.subscribe(`/topic/room/${roomId}`, (msg: IMessage) => {
      try {
        const state: CoopRoomState = JSON.parse(msg.body);
        this.roomStateSubject.next(state);
      } catch {
        this.errorSubject.next('Erreur de lecture de la mise à jour de salle.');
      }
    });

    const chatSub = this.stompClient.subscribe(`/topic/room/${roomId}/chat`, (msg: IMessage) => {
      try {
        const chatMsg: CoopChatMessage = JSON.parse(msg.body);
        this.chatMessagesSubject.next(chatMsg);
      } catch {
        // ignore
      }
    });

    const scenarioSub = this.stompClient.subscribe(`/topic/room/${roomId}/scenario`, (msg: IMessage) => {
      try {
        const state: CoopRoomState = JSON.parse(msg.body);
        this.roomStateSubject.next(state);
      } catch {
        // ignore
      }
    });

    this.roomSubscriptions = [roomSub, chatSub, scenarioSub];
  }

  private subscribeToDuel(duelId: string): void {
    if (!this.stompClient) return;
    this.clearDuelSubscription();

    this.duelSubscription = this.stompClient.subscribe(`/topic/duel/${duelId}`, (msg: IMessage) => {
      try {
        const incoming: CoopDuelStateDto = JSON.parse(msg.body);
        const prev = this.duelStateSubject.value;
        const merged: CoopDuelStateDto = (prev && prev.duelId === incoming.duelId)
          ? {
              ...incoming,
              myTeam: incoming.myTeam ?? prev.myTeam ?? null,
              myRoomId: incoming.myRoomId ?? prev.myRoomId ?? null
            }
          : incoming;
        this.duelStateSubject.next(merged);
      } catch {
        this.errorSubject.next('Erreur de lecture de la mise à jour du Duel.');
      }
    });
  }

  private clearDuelSubscription(): void {
    if (this.duelSubscription) {
      try {
        this.duelSubscription.unsubscribe();
      } catch {
        // ignore
      }
      this.duelSubscription = null;
    }
  }

  private clearRoomSubscriptions(): void {
    this.roomSubscriptions.forEach((s) => {
      try {
        s.unsubscribe();
      } catch {
        // ignore
      }
    });
    this.roomSubscriptions = [];
  }

  disconnectDuelOnly(): void {
    this.clearDuelSubscription();
    this.currentDuelId = null;
  }

  disconnectRoomOnly(): void {
    this.clearRoomSubscriptions();
    this.currentRoomId = null;
  }

  disconnectWs(): void {
    this.clearRoomSubscriptions();
    this.clearDuelSubscription();
    if (this.matchmakingSub) {
      try {
        this.matchmakingSub.unsubscribe();
      } catch {
        // ignore
      }
      this.matchmakingSub = null;
    }
    if (this.stompClient) {
      try {
        this.stompClient.deactivate();
      } catch {
        // ignore
      }
      this.stompClient = null;
    }
    this.connectedSubject.next(false);
    this.currentRoomId = null;
    this.currentDuelId = null;
  }

  pushRoomState(state: CoopRoomState | null): void {
    this.roomStateSubject.next(state);
  }

  pushDuelState(state: CoopDuelStateDto | null): void {
    if (!state) {
      this.duelStateSubject.next(null);
      return;
    }
    const prev = this.duelStateSubject.value;
    const merged: CoopDuelStateDto = (prev && prev.duelId === state.duelId)
      ? {
          ...state,
          myTeam: state.myTeam ?? prev.myTeam ?? null,
          myRoomId: state.myRoomId ?? prev.myRoomId ?? null
        }
      : state;
    this.duelStateSubject.next(merged);
  }

  private buildWebSocketUrl(): string {
    const base = environment.apiUrl.replace(/\/api\/?$/, '');
    if (base.startsWith('https://')) {
      return base.replace('https://', 'wss://') + '/ws-coop';
    }
    return base.replace('http://', 'ws://') + '/ws-coop';
  }

  ngOnDestroy(): void {
    this.disconnectWs();
  }
}
