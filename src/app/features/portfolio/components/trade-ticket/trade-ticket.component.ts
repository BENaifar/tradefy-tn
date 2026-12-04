import { HttpClient } from '@angular/common/http';
import { AuthService } from '../../../../core/services/auth.service';
import { environment } from '../../../../../environments/environment';
import { toPortfolioError } from '../../errors/portfolio-error.handler';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { FormControl, FormGroup, ValidationErrors, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { EMPTY, Observable, Subject, Subscription, catchError, exhaustMap, tap } from 'rxjs';
import { SegmentOption } from '../../../../shared/ui/components/tx-segmented/tx-segmented.component';
import { fmtMoney } from '../../../../shared/ui/util/format';
import { applyFieldErrors, controlError } from '../../../../shared/ui/util/form-errors';
import { ToastService } from '../../../../shared/ui/util/toast.service';
import { TradePrefill, TradeTicketService } from '../../../../shared/ui/util/trade-ticket.service';
import { blockNonDigits, decimalValidator, integerValidator, parseDecimal } from '../../../../shared/ui/validators/tx-validators';
import { QuoteResponse } from '../../../market-data/models/market-data.model';
import { QuoteStore } from '../../../market-data/services/quote.store';
import { PortfolioApiError } from '../../models/portfolio.model';

import { PortfolioStore, PortfolioVm } from '../../services/portfolio.store';

/** The server computes the final amounts: these constants only drive the labelled estimate. */
const FEE_RATE = 0.004;
const BUY_BUFFER = 1.05; // a market BUY reserves 5 % above the last price

interface Estimate {
  price: number | null;
  gross: number | null;
  fee: number | null;
  total: number | null;
  cashAfter: number | null;
  sharesAfter: number | null;
  problem: string;
}

interface TicketOrder {
  ticker: string;
  side: 'BUY' | 'SELL';
  quantity: number;
  type: 'LIMIT' | 'MARKET';
  timeInForce: 'DAY' | 'GTC';
  limitPrice?: number;
}

interface Preview {
  allowed: boolean;
  estimatedPrice: number;
  estimatedFee: number;
  errors: string[];
  warnings: string[];
}

interface OrderResult {
  id: string;
  ticker: string;
  status: string;
  quantity: number;
  filledQuantity: number;
  remainingQuantity: number;
  reason?: string;
}

@Component({
  selector: 'app-trade-ticket',
  templateUrl: './trade-ticket.component.html',
  styleUrls: ['./trade-ticket.component.scss']
})
export class TradeTicketComponent implements OnInit, OnDestroy {
  open = false;
  readonly sideOptions: SegmentOption[] = [{ value: 'BUY', label: 'Buy' }, { value: 'SELL', label: 'Sell' }];
  form = new FormGroup({
    validity: new FormControl<'DAY' | 'GTC'>('DAY', {nonNullable: true}),
    ticker: new FormControl<string>('', { nonNullable: true, validators: [Validators.required] }),
    side: new FormControl<'BUY' | 'SELL'>('BUY', { nonNullable: true }),
    quantity: new FormControl<string>('', { nonNullable: true, validators: [integerValidator(1)] }),
    price: new FormControl<string>('', { nonNullable: true, validators: [decimalValidator({ min: 0, exclusiveMin: true, maxDecimals: 3 })] })
  });
  quote: QuoteResponse | null = null;
  vm: PortfolioVm | null = null;
  est: Estimate = { price: null, gross: null, fee: null, total: null, cashAfter: null, sharesAfter: null, problem: '' };
  step: 'form' | 'review' | 'recover' | 'done' = 'form';
  pending = false;
  formError = '';
  result: OrderResult | null = null;
  preview: Preview | null = null;
  private reviewed: TicketOrder | null = null;
  private orderKey = '';
  private readonly ordersUrl = environment.apiUrl + '/trading/orders';
  readonly blockNonDigits = blockNonDigits;
  readonly controlError = controlError;
  readonly fmtMoney = fmtMoney;

  private subs = new Subscription();
  private quoteSub?: Subscription;
  private submit$ = new Subject<void>();

  constructor(
    private state: TradeTicketService,
    private quotes: QuoteStore,
    private store: PortfolioStore,
    private http: HttpClient,
    private toast: ToastService,
    private router: Router,
    private auth: AuthService
  ) {}

  ngOnInit(): void {
    this.subs.add(this.state.state$.subscribe(s => {
      if (s) this.show(s); else this.open = false;
    }));
    this.subs.add(this.store.vm$.subscribe(vm => { this.vm = vm; this.recompute(); }));
    this.subs.add(this.form.valueChanges.subscribe(() => { this.formError = ''; this.preview = null; this.reviewed = null; this.orderKey = ''; this.step = 'form'; this.recompute(); }));
    // exhaustMap: a second click while a request is pending is ignored.
    this.subs.add(this.submit$.pipe(exhaustMap(() => this.execute())).subscribe());
  }

  ngOnDestroy(): void { this.subs.unsubscribe(); this.quoteSub?.unsubscribe(); }

  // ---------------------------------------------------------------- open / close
  private show(p: TradePrefill): void {
    this.open = true;
    this.step = 'form';
    this.result = null;
    this.formError = '';
    this.form.reset({ ticker: p.ticker ?? '', side: p.side ?? 'BUY', quantity: p.quantity ? String(p.quantity) : '', price: '' });
    try {
      const stored = localStorage.getItem(this.storageKey());
      if (stored) {
        const {key, order} = JSON.parse(stored) as {key: string; order: TicketOrder};
        this.form.patchValue({ticker: order.ticker, side: order.side, quantity: String(order.quantity),
          validity: order.timeInForce, price: order.limitPrice?.toString() ?? ''}, {emitEvent: false});
        this.reviewed = order;
        this.orderKey = key;
        this.step = 'recover';
      }
    } catch {
      this.formError = 'Order recovery storage is unavailable.';
    }
    this.watchQuote(this.ticker);
    this.store.ensureLoaded();
    this.store.refresh();
  }

  close(): void { if (!this.pending) this.state.close(); }

  private watchQuote(ticker: string): void {
    this.quoteSub?.unsubscribe();
    this.quote = null;
    if (!ticker) { this.recompute(); return; }
    this.quoteSub = this.quotes.quote$(ticker).subscribe(q => { this.quote = q; this.updatePriceValidator(); this.recompute(); });
  }

  /** The ticker must exist in the quote store: it is picked from the list, never typed free-hand. */
  pickTicker(t: string): void {
    this.form.controls.ticker.setValue(t);
    this.watchQuote(t);
  }
  clearTicker(): void { this.form.controls.ticker.setValue(''); this.watchQuote(''); }

  setSide(v: string): void { this.form.controls.side.setValue(v as 'BUY' | 'SELL'); }
  private updatePriceValidator(): void {
    const q = this.quote;
    const rules = { min: 0, exclusiveMin: true, maxDecimals: 3 };
    const base = decimalValidator(rules);
    this.form.controls.price.setValidators((c): ValidationErrors | null => {
      const e = base(c);
      if (e) return e;
      const n = parseDecimal(c.value);
      if (n !== null && q && Number.isFinite(q.lowerLimit) && Number.isFinite(q.upperLimit) && (n < q.lowerLimit || n > q.upperLimit)) {
        return { limits: { message: `Must be within ${q.lowerLimit.toFixed(3)} – ${q.upperLimit.toFixed(3)}.` } };
      }
      return null;
    });
    this.form.controls.price.updateValueAndValidity({ emitEvent: false });
  }

  // ---------------------------------------------------------------- derived values
  get ticker(): string { return this.form.controls.ticker.value; }
  get side(): 'BUY' | 'SELL' { return this.form.controls.side.value; }
  get qty(): number { const s = this.form.controls.quantity.value; return /^\d+$/.test(s) ? Number(s) : 0; }
  get userPrice(): number | null { return parseDecimal(this.form.controls.price.value); }
  get availableCash(): number { return this.vm?.buyingPower?.availableCash ?? 0; }
  get sharesAvailable(): number { return this.vm?.buyingPower?.availableShares?.[this.ticker] ?? 0; }
  get sharesHeld(): number { return this.vm?.positions?.find(p => p.ticker === this.ticker)?.quantity ?? 0; }
  get tickerKnown(): boolean { return !!this.ticker && this.quotes.has(this.ticker); }
  get canReview(): boolean { return this.form.valid && this.tickerKnown && this.qty > 0 && !this.est.problem; }
  get title(): string { return this.step === 'done' ? 'Order result' : 'Place a trade'; }

  /** Whole shares for the quick chips (BUY: share of buying power, SELL: share of available shares). */
  chip(pct: number | 'max'): void {
    let n = 0;
    if (this.side === 'BUY') {
      const px = this.userPrice ?? this.quote?.last ?? 0;
      const per = this.userPrice !== null ? px * (1 + FEE_RATE) : px * BUY_BUFFER * (1 + FEE_RATE);
      const max = per > 0 ? Math.floor(this.availableCash / per) : 0;
      n = pct === 'max' ? max : Math.floor(max * (pct / 100));
    } else {
      n = pct === 'max' ? this.sharesAvailable : Math.floor(this.sharesAvailable * (pct / 100));
    }
    this.form.controls.quantity.setValue(String(Math.max(0, n)));
    this.form.controls.quantity.markAsDirty();
  }

  private recompute(): void {
    const px = this.userPrice ?? this.quote?.last ?? null;
    const q = this.qty;
    const e: Estimate = { price: px, gross: null, fee: null, total: null, cashAfter: null, sharesAfter: null, problem: '' };
    if (px !== null && q > 0) {
      e.gross = q * px;
      e.fee = e.gross * FEE_RATE;
      if (this.side === 'BUY') {
        e.total = e.gross + e.fee;
        e.cashAfter = this.availableCash - e.total;
        e.sharesAfter = this.sharesHeld + q;
        // Market BUY check: qty × last × 1.05 × 1.004 ≤ availableCash (5 % reservation buffer)
        if (this.vm?.buyingPower && this.userPrice === null && this.quote) {
          const need = q * this.quote.last * BUY_BUFFER * (1 + FEE_RATE);
          if (need > this.availableCash) {
            e.problem = `A market buy reserves a 5 % price buffer: this needs about ${fmtMoney(need)} but you have ${fmtMoney(this.availableCash)} available. Lower the quantity or enter a price.`;
          }
        } else if (this.vm?.buyingPower && e.total > this.availableCash) {
          e.problem = `This needs about ${fmtMoney(e.total)} but you have ${fmtMoney(this.availableCash)} available.`;
        }
      } else {
        e.total = e.gross - e.fee;
        e.cashAfter = this.availableCash + e.total;
        e.sharesAfter = this.sharesHeld - q;
        if (this.vm?.buyingPower && q > this.sharesAvailable) {
          e.problem = `You can sell at most ${this.sharesAvailable} available share${this.sharesAvailable === 1 ? '' : 's'} of ${this.ticker}.`;
        }
      }
    }
    this.est = e;
  }

  // ---------------------------------------------------------------- flow
  review(): void {
    this.form.markAllAsTouched();
    if (!this.canReview || this.pending) return;
    const limit = this.userPrice;
    const order: TicketOrder = { ticker: this.ticker, side: this.side, quantity: this.qty,
      type: limit === null ? 'MARKET' : 'LIMIT', timeInForce: this.form.controls.validity.value,
      ...(limit === null ? {} : { limitPrice: limit }) };
    this.pending = true;
    this.subs.add(this.http.post<{data: Preview}>(this.ordersUrl + '/preview', order).subscribe({
      next: ({data}) => {
        this.pending = false;
        this.preview = data;
        if (!data.allowed) { this.formError = data.errors.join(', '); return; }
        this.reviewed = order;
        this.orderKey ||= crypto.randomUUID();
        this.step = 'review';
      },
      error: err => this.onError(toPortfolioError(err))
    }));
  }
  back(): void { this.step = 'form'; this.formError = ''; }
  confirm(): void { if (!this.pending) this.submit$.next(); }

  get reviewText(): string {
    const verb = this.side === 'BUY' ? 'Buy' : 'Sell';
    const at = this.userPrice !== null ? '' : '~';
    return `${verb} ${this.qty} ${this.ticker} at ${at}${fmtMoney(this.est.price)} for ${at}${fmtMoney(this.est.total)}.`;
  }

  private storageKey(): string {
    const id = this.auth.currentUserValue?.id;
    if (id == null) throw new Error('Sign in to submit an order.');
    return 'tradefy.pending-order.' + id;
  }

  private execute(): Observable<unknown> {
    this.pending = true;
    this.formError = '';
    if (!this.reviewed) { this.pending = false; return EMPTY; }
    let slot: string;
    try {
      slot = this.storageKey();
      const stored = localStorage.getItem(slot);
      if (stored && JSON.parse(stored).key !== this.orderKey) {
        this.pending = false;
        this.show({});
        return EMPTY;
      }
      localStorage.setItem(slot, JSON.stringify({key: this.orderKey, order: this.reviewed}));
    } catch {
      this.pending = false;
      this.formError = 'Enable browser storage to safely submit or recover this order.';
      return EMPTY;
    }
    const clearSubmission = () => {
      const stored = localStorage.getItem(slot);
      if (stored && JSON.parse(stored).key === this.orderKey) localStorage.removeItem(slot);
    };
    return this.http.post<{data: OrderResult}>(this.ordersUrl, this.reviewed, {
      headers: { 'Idempotency-Key': this.orderKey }
    }).pipe(
      tap(({data}) => {
        this.pending = false;
        clearSubmission();
        this.result = data;
        this.step = 'done';
        this.store.refresh();
      }),
      catchError(err => {
        const failure = toPortfolioError(err);
        this.pending = false;
        if ([400, 422].includes(failure.status)) {
          clearSubmission();
          this.onError(failure);
        } else {
          this.step = 'recover';
          this.formError = failure.message;
        }
        return EMPTY;
      })
    );
  }

  private onError(e: PortfolioApiError): void {
    this.pending = false;
    this.step = 'form';
    const leftover = applyFieldErrors(this.form, e.fieldErrors);
    this.formError = leftover.length ? leftover.join(' ') : e.message;
    this.toast.reportError(e);
  }

  tradeAgain(): void {
    const t = this.ticker;
    this.step = 'form';
    this.result = null;
    this.form.reset({ ticker: t, side: this.side, quantity: '', price: '' });
    this.store.refresh();
  }

  viewPosition(): void {
    const t = this.ticker;
    this.close();
    void this.router.navigate(['/portfolio/positions'], { queryParams: { position: t } });
  }
}
