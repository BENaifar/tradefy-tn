import { Component, OnDestroy, OnInit } from '@angular/core';
import { Subscription, interval } from 'rxjs';
import { SegmentOption } from '../../../../shared/ui/components/tx-segmented/tx-segmented.component';
import { ToastService } from '../../../../shared/ui/util/toast.service';
import {
  CopyApiError, CopyOffer, FollowerFeeSummary, MasterEarnings, MasterProfile, MasterTraderSummary,
  SubscriptionResponse
} from '../../models/copy-trading.model';
import { CopyNotificationService } from '../../services/copy-notification.service';
import { CopyTradingService } from '../../services/copy-trading.service';

type Tab = 'offers' | 'discover' | 'fees' | 'master';

interface EditableLimits {
  id: number;
  budget: number;
  perTrade: number;
}

/**
 * Copy trading, semi-automatic by design: a master's fill creates an offer and nothing else. The follower must
 * press Copy, and the backend re-reads the price, the budget, the cash and the holdings before executing.
 * Commissions are shown with the high-water mark that produced them, so a fee can always be traced.
 */
@Component({
  selector: 'app-copy-trading',
  templateUrl: './copy-trading.component.html',
  styleUrls: ['./copy-trading.component.scss']
})
export class CopyTradingComponent implements OnInit, OnDestroy {
  readonly tabOptions: SegmentOption[] = [
    { value: 'offers', label: 'Offers' }, { value: 'discover', label: 'Discover' },
    { value: 'fees', label: 'Fees' }, { value: 'master', label: 'Master' }
  ];

  tab: Tab = 'offers';
  pending: CopyOffer[] = [];
  history: CopyOffer[] = [];
  masters: MasterTraderSummary[] = [];
  subscriptions: SubscriptionResponse[] = [];
  fees: FollowerFeeSummary[] = [];
  profile: MasterProfile | null = null;
  earnings: MasterEarnings | null = null;

  loading = false;
  error = '';
  busyId: number | null = null;
  now = Date.now();

  form = { masterUserId: null as number | null, budget: 20000, perTrade: 5000 };
  editing: EditableLimits | null = null;
  savingLimits = false;

  masterEnabled = false;
  feePct = 10;
  savingProfile = false;

  private pendingSub?: Subscription;
  private clockSub?: Subscription;
  private loadSub = new Subscription();
  private lastExpiryCheck = 0;

  constructor(private api: CopyTradingService, private notifications: CopyNotificationService,
              private toast: ToastService) {}

  ngOnInit(): void {
    this.pendingSub = this.notifications.pending$.subscribe(list => (this.pending = list));
    this.clockSub = interval(1000).subscribe(() => {
      this.now = Date.now();
      this.expireStale();
    });
    this.notifications.refresh();
    this.loadAll();
  }

  ngOnDestroy(): void {
    this.pendingSub?.unsubscribe();
    this.clockSub?.unsubscribe();
    this.loadSub.unsubscribe();
  }

  // ---------------------------------------------------------------- loading

  loadAll(): void {
    this.loadSub.unsubscribe();
    this.loadSub = new Subscription();
    this.loading = true;
    this.error = '';
    this.loadSub.add(this.api.offers().subscribe({
      next: list => { this.history = list; this.loading = false; },
      error: (e: CopyApiError) => this.fail(e)
    }));
    this.loadSub.add(this.api.masters().subscribe({ next: m => (this.masters = m), error: (e: CopyApiError) => this.fail(e) }));
    this.loadSub.add(this.api.subscriptions().subscribe({ next: s => (this.subscriptions = s), error: (e: CopyApiError) => this.fail(e) }));
    this.loadSub.add(this.api.fees().subscribe({ next: f => (this.fees = f), error: (e: CopyApiError) => this.fail(e) }));
    this.loadSub.add(this.api.masterProfile().subscribe({ next: p => this.setProfile(p), error: (e: CopyApiError) => this.fail(e) }));
    this.loadSub.add(this.api.earnings().subscribe({ next: e => (this.earnings = e), error: (e: CopyApiError) => this.fail(e) }));
  }

  private reloadAfterDecision(): void {
    this.notifications.refresh();
    this.api.offers().subscribe({ next: l => (this.history = l), error: () => {} });
    this.api.fees().subscribe({ next: f => (this.fees = f), error: () => {} });
    this.api.earnings().subscribe({ next: e => (this.earnings = e), error: () => {} });
  }

  private setProfile(p: MasterProfile): void {
    this.profile = p;
    this.masterEnabled = p.enabled;
    this.feePct = Math.round(p.performanceFeeRate * 10000) / 100;
  }

  private fail(e: CopyApiError): void {
    this.loading = false;
    this.error = e.message;
    if (e.kind === 'network' || e.kind === 'forbidden' || e.kind === 'server') this.toast.error(e.message);
  }

  // ---------------------------------------------------------------- offers

  copy(o: CopyOffer): void {
    if (this.busyId !== null) return;
    this.busyId = o.id;
    this.notifications.accept(o.id).subscribe({
      next: r => {
        this.busyId = null;
        this.toast.success(`Copied ${r.executedQuantity ?? 0} ${r.ticker} at ${r.executedPrice ?? 0} TND`);
        this.reloadAfterDecision();
      },
      error: (e: CopyApiError) => {
        this.busyId = null;
        this.toast.error(e.message);
        this.reloadAfterDecision();
      }
    });
  }

  rejectOffer(o: CopyOffer): void {
    if (this.busyId !== null) return;
    this.busyId = o.id;
    this.notifications.reject(o.id).subscribe({
      next: () => {
        this.busyId = null;
        this.toast.info(`Offer rejected: ${o.side} ${o.ticker}`);
        this.reloadAfterDecision();
      },
      error: (e: CopyApiError) => {
        this.busyId = null;
        this.toast.error(e.message);
        this.reloadAfterDecision();
      }
    });
  }

  secondsLeft(o: CopyOffer): number {
    return Math.max(0, Math.round((new Date(o.expiresAt).getTime() - this.now) / 1000));
  }

  countdown(seconds: number): string {
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return `${m}:${s.toString().padStart(2, '0')}`;
  }

  /** Width of the countdown bar, from the offer's own window. */
  progress(o: CopyOffer): number {
    const start = new Date(o.createdAt).getTime();
    const end = new Date(o.expiresAt).getTime();
    if (!(end > start)) return 0;
    return Math.max(0, Math.min(100, ((end - this.now) / (end - start)) * 100));
  }

  private expireStale(): void {
    if (this.busyId !== null || !this.pending.some(o => this.secondsLeft(o) <= 0)) return;
    if (this.now - this.lastExpiryCheck < 4000) return;
    this.lastExpiryCheck = this.now;
    this.notifications.refresh();
  }

  statusClass(status: string): string {
    return status === 'EXECUTED' ? 'pos' : status === 'PENDING' ? 'warn' : status === 'FAILED' ? 'neg' : '';
  }

  sideClass(side: string): string { return side === 'BUY' ? 'pos' : 'neg'; }

  // ---------------------------------------------------------------- subscriptions

  chooseMaster(m: MasterTraderSummary): void {
    this.form.masterUserId = m.userId;
    this.tab = 'discover';
  }

  follow(): void {
    if (this.form.masterUserId === null) {
      this.toast.info('Choose a master trader first');
      return;
    }
    this.api.subscribe({
      masterUserId: this.form.masterUserId,
      copyBudget: this.form.budget,
      maxPerTradeAmount: this.form.perTrade
    }).subscribe({
      next: s => {
        this.toast.success(`Following ${s.masterName}`);
        this.form.masterUserId = null;
        this.reloadStructure();
      },
      error: (e: CopyApiError) => this.toast.error(e.message)
    });
  }

  startEdit(s: SubscriptionResponse): void {
    this.editing = { id: s.id, budget: s.copyBudget, perTrade: s.maxPerTradeAmount };
  }

  cancelEdit(): void { this.editing = null; }

  saveEdit(): void {
    if (!this.editing) return;
    this.savingLimits = true;
    this.api.updateSubscription(this.editing.id, {
      copyBudget: this.editing.budget, maxPerTradeAmount: this.editing.perTrade
    }).subscribe({
      next: () => {
        this.savingLimits = false;
        this.editing = null;
        this.toast.success('Limits updated');
        this.reloadStructure();
      },
      error: (e: CopyApiError) => { this.savingLimits = false; this.toast.error(e.message); }
    });
  }

  unsubscribe(s: SubscriptionResponse): void {
    this.api.unsubscribe(s.id).subscribe({
      next: () => {
        this.toast.info(`No longer following ${s.masterName}`);
        this.reloadStructure();
      },
      error: (e: CopyApiError) => this.toast.error(e.message)
    });
  }

  private reloadStructure(): void {
    this.api.subscriptions().subscribe({ next: s => (this.subscriptions = s), error: () => {} });
    this.api.masters().subscribe({ next: m => (this.masters = m), error: () => {} });
    this.api.fees().subscribe({ next: f => (this.fees = f), error: () => {} });
    this.api.offers().subscribe({ next: l => (this.history = l), error: () => {} });
  }

  // ---------------------------------------------------------------- master side

  saveProfile(): void {
    const rate = this.feePct / 100;
    const max = this.profile?.maxPerformanceFeeRate ?? 0.25;
    if (!Number.isFinite(rate) || rate < 0 || rate > max) {
      this.toast.error(`The performance fee must be between 0 and ${(max * 100).toFixed(0)} %`);
      return;
    }
    this.savingProfile = true;
    this.api.updateMasterProfile({ enabled: this.masterEnabled, performanceFeeRate: rate }).subscribe({
      next: p => {
        this.savingProfile = false;
        this.setProfile(p);
        this.toast.success(p.enabled ? 'Master mode is on' : 'Master mode is off');
        this.api.earnings().subscribe({ next: e => (this.earnings = e), error: () => {} });
      },
      error: (e: CopyApiError) => { this.savingProfile = false; this.toast.error(e.message); }
    });
  }

  // ---------------------------------------------------------------- presentation

  pct(rate: number): string { return (rate * 100).toFixed(2) + ' %'; }

  valueClass(v: number | null | undefined): string {
    return v === null || v === undefined || v === 0 ? '' : v > 0 ? 'pos' : 'neg';
  }

  trackId(_: number, item: { id: number }): number { return item.id; }
}
