import { TestBed } from '@angular/core/testing';
import { BehaviorSubject, Subject, of } from 'rxjs';
import { AuthService } from '../../../core/services/auth.service';
import { User } from '../../../core/models/user.model';
import { StompService } from '../../market-data/services/stomp.service';
import { CopyOffer, CopyOfferEvent } from '../models/copy-trading.model';
import { CopyNotificationService } from './copy-notification.service';
import { CopyTradingService } from './copy-trading.service';

function offer(id: number): CopyOffer {
  return {
    id, masterUserId: 9, masterName: 'M. Trader', ticker: 'TJARI', side: 'BUY', masterQuantity: 10,
    masterPrice: 48.5, suggestedQuantity: 10, status: 'PENDING', createdAt: '2026-01-01T10:00:00Z',
    expiresAt: '2026-01-01T10:15:00Z', secondsRemaining: 900, decidedAt: null, executedQuantity: null,
    executedPrice: null, executionId: null, note: null, realizedPnl: null, commission: null
  };
}

function user(id: number): User {
  return { id, firstName: 'A', lastName: 'B', email: 'a@b.tn', role: 'ROLE_USER', enabled: true,
    accountNonLocked: true, createdAt: '', updatedAt: '' };
}

describe('CopyNotificationService', () => {
  let api: { offers: jasmine.Spy; accept: jasmine.Spy; reject: jasmine.Spy };
  let topic: Subject<CopyOfferEvent>;
  let users$: BehaviorSubject<User | null>;
  let resumed$: Subject<void>;
  let watch: jasmine.Spy;
  let service: CopyNotificationService;

  beforeEach(() => {
    topic = new Subject<CopyOfferEvent>();
    users$ = new BehaviorSubject<User | null>(null);
    resumed$ = new Subject<void>();
    watch = jasmine.createSpy('watch').and.returnValue(topic.asObservable());
    api = {
      offers: jasmine.createSpy('offers').and.returnValue(of([offer(1), offer(2)])),
      accept: jasmine.createSpy('accept').and.returnValue(of(offer(1))),
      reject: jasmine.createSpy('reject').and.returnValue(of(offer(1)))
    };
    TestBed.configureTestingModule({
      providers: [
        { provide: CopyTradingService, useValue: api },
        { provide: StompService, useValue: { watch, resumed$ } },
        { provide: AuthService, useValue: { currentUser$: users$.asObservable() } }
      ]
    });
    service = TestBed.inject(CopyNotificationService);
  });

  it('counts the pending offers of the signed-in follower on their own topic', () => {
    const counts: number[] = [];
    service.count$.subscribe(n => counts.push(n));

    users$.next(user(7));

    expect(watch).toHaveBeenCalledWith('/topic/copy/7');
    expect(api.offers).toHaveBeenCalledWith('PENDING');
    expect(counts[counts.length - 1]).toBe(2);
  });

  it('reloads the list when an offer is pushed and when the tab comes back', () => {
    users$.next(user(7));
    api.offers.calls.reset();

    topic.next({ offerId: 3, followerUserId: 7, masterUserId: 9, ticker: 'TJARI', side: 'SELL',
      proposedQuantity: 5, masterPrice: 50, expiresAt: '2026-01-01T10:15:00Z' });
    expect(api.offers).toHaveBeenCalledTimes(1);

    resumed$.next();
    expect(api.offers).toHaveBeenCalledTimes(2);
  });

  it('forwards the decision to the API and clears everything on logout', () => {
    users$.next(user(7));
    service.accept(1).subscribe();
    service.reject(2).subscribe();
    expect(api.accept).toHaveBeenCalledWith(1);
    expect(api.reject).toHaveBeenCalledWith(2);

    const counts: number[] = [];
    service.count$.subscribe(n => counts.push(n));
    users$.next(null);
    expect(counts[counts.length - 1]).toBe(0);
  });
});
