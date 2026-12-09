import { Injectable, OnDestroy } from '@angular/core';
import { BehaviorSubject, Observable, Subject, Subscription } from 'rxjs';
import { AuthService } from '../../../core/services/auth.service';
import { StompService } from '../../market-data/services/stomp.service';
import { CopyOffer, CopyOfferEvent } from '../models/copy-trading.model';
import { CopyTradingService } from './copy-trading.service';

/**
 * The app-wide inbox of copy offers. It listens to the follower's private topic /topic/copy/{userId}, keeps the
 * pending list and its badge count fresh, and reloads over REST whenever a frame arrives (a frame only says
 * "something changed"; the amounts always come from the authenticated API). Nothing is executed from a frame.
 */
@Injectable({ providedIn: 'root' })
export class CopyNotificationService implements OnDestroy {
  private readonly pendingSubject = new BehaviorSubject<CopyOffer[]>([]);
  private readonly countSubject = new BehaviorSubject<number>(0);
  private readonly incomingSubject = new Subject<CopyOfferEvent>();

  readonly pending$ = this.pendingSubject.asObservable();
  readonly count$ = this.countSubject.asObservable();
  /** Fires once per pushed offer, for a toast in the shell. */
  readonly incoming$ = this.incomingSubject.asObservable();

  private userId: number | null = null;
  private readonly authSub: Subscription;
  private readonly resumedSub: Subscription;
  private topicSub?: Subscription;

  constructor(private api: CopyTradingService, private stomp: StompService, auth: AuthService) {
    this.authSub = auth.currentUser$.subscribe(u => (u ? this.start(u.id) : this.stop()));
    this.resumedSub = this.stomp.resumed$.subscribe(() => this.refresh());
  }

  /** Reloads the pending offers (after an accept/reject, or when the tab becomes visible again). */
  refresh(): void {
    if (this.userId === null) return;
    this.api.offers('PENDING').subscribe({
      next: list => this.set(list),
      error: () => { /* the badge is not worth an error toast: the page reports its own failures */ }
    });
  }

  set(list: CopyOffer[]): void {
    this.pendingSubject.next(list);
    this.countSubject.next(list.length);
  }

  accept(id: number): Observable<CopyOffer> { return this.api.accept(id); }

  reject(id: number): Observable<CopyOffer> { return this.api.reject(id); }

  ngOnDestroy(): void {
    this.stop();
    this.authSub.unsubscribe();
    this.resumedSub.unsubscribe();
  }

  private start(userId: number): void {
    if (this.userId === userId) return;
    this.stop();
    this.userId = userId;
    this.topicSub = this.stomp.watch<CopyOfferEvent>(`/topic/copy/${userId}`).subscribe(e => {
      this.incomingSubject.next(e);
      this.refresh();
    });
    this.refresh();
  }

  private stop(): void {
    this.topicSub?.unsubscribe();
    this.topicSub = undefined;
    this.userId = null;
    this.set([]);
  }
}
