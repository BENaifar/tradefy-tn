import { of, throwError } from 'rxjs';
import { ToastService } from '../../../../shared/ui/util/toast.service';
import { CopyOffer, FollowerFeeSummary, MasterEarnings, MasterProfile } from '../../models/copy-trading.model';
import { CopyNotificationService } from '../../services/copy-notification.service';
import { CopyTradingService } from '../../services/copy-trading.service';
import { CopyTradingComponent } from './copy-trading.component';

function offer(id: number, side: 'BUY' | 'SELL' = 'BUY'): CopyOffer {
  return {
    id, masterUserId: 9, masterName: 'M. Trader', ticker: 'TJARI', side, masterQuantity: 10,
    masterPrice: 48.5, suggestedQuantity: 10, status: 'PENDING', createdAt: '2026-01-01T10:00:00Z',
    expiresAt: '2026-01-01T10:15:00Z', secondsRemaining: 900, decidedAt: null, executedQuantity: null,
    executedPrice: null, executionId: null, note: null, realizedPnl: null, commission: null
  };
}

const profile: MasterProfile = {
  userId: 9, displayName: 'M. Trader', enabled: true, performanceFeeRate: 0.1,
  minPerformanceFeeRate: 0, maxPerformanceFeeRate: 0.25, earningsBalance: 0, followers: 0, commissionsPaid: 0
};

const fee: FollowerFeeSummary = {
  masterUserId: 9, masterName: 'M. Trader', performanceFeeRate: 0.1, cumulativeRealizedProfit: 82.34,
  highWaterMark: 82.34, billableNow: 0, totalCharged: 8.234, pendingAmount: 0, commissions: []
};

describe('CopyTradingComponent', () => {
  let api: jasmine.SpyObj<CopyTradingService>;
  let notifications: jasmine.SpyObj<CopyNotificationService>;
  let toast: jasmine.SpyObj<ToastService>;
  let component: CopyTradingComponent;

  beforeEach(() => {
    api = jasmine.createSpyObj<CopyTradingService>('CopyTradingService', [
      'offers', 'masters', 'subscriptions', 'fees', 'masterProfile', 'earnings', 'accept', 'reject',
      'subscribe', 'updateSubscription', 'unsubscribe', 'updateMasterProfile'
    ]);
    api.offers.and.returnValue(of([offer(1)]));
    api.masters.and.returnValue(of([]));
    api.subscriptions.and.returnValue(of([]));
    api.fees.and.returnValue(of([fee]));
    api.masterProfile.and.returnValue(of(profile));
    api.earnings.and.returnValue(of({} as MasterEarnings));

    notifications = jasmine.createSpyObj<CopyNotificationService>('CopyNotificationService',
      ['refresh', 'accept', 'reject'], { pending$: of([]) });
    notifications.accept.and.returnValue(of(offer(1)));
    notifications.reject.and.returnValue(of(offer(1)));

    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'info', 'error']);
    component = new CopyTradingComponent(api, notifications, toast);
    component.ngOnInit();
  });

  afterEach(() => component.ngOnDestroy());

  it('shows the fee as a percentage of the realised profit', () => {
    expect(component.pct(0.1)).toBe('10.00 %');
    expect(component.pct(0.0125)).toBe('1.25 %');
  });

  it('counts an offer down from its own deadline and marks it urgent under a minute', () => {
    const o = offer(1);
    component.now = new Date('2026-01-01T10:00:00Z').getTime();
    expect(component.secondsLeft(o)).toBe(900);
    expect(component.countdown(900)).toBe('15:00');

    component.now = new Date('2026-01-01T10:14:30Z').getTime();
    expect(component.secondsLeft(o)).toBe(30);
    expect(component.secondsLeft(o) <= 60).toBeTrue();
    expect(component.progress(o)).toBeCloseTo(3.33, 1);

    component.now = new Date('2026-01-01T10:16:00Z').getTime();
    expect(component.secondsLeft(o)).toBe(0);
  });

  it('sends exactly the clicked offer to the API and refreshes afterwards', () => {
    component.copy(offer(1));
    expect(notifications.accept).toHaveBeenCalledOnceWith(1);
    expect(toast.success).toHaveBeenCalled();
    expect(notifications.refresh).toHaveBeenCalled();
  });

  it('reports a refused copy and leaves the offer actionable', () => {
    notifications.accept.and.returnValue(throwError(() => ({ kind: 'bad-request', status: 400,
      message: 'No copy budget left for this master', path: '' })));
    component.copy(offer(2));
    expect(component.busyId).toBeNull();
    expect(toast.error).toHaveBeenCalledWith('No copy budget left for this master');
  });

  it('maps statuses to readable badges', () => {
    expect(component.statusClass('EXECUTED')).toBe('pos');
    expect(component.statusClass('FAILED')).toBe('neg');
    expect(component.statusClass('PENDING')).toBe('warn');
    expect(component.sideClass('SELL')).toBe('neg');
  });
});
