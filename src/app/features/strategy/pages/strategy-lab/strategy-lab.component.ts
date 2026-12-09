import { Component, OnDestroy, OnInit } from '@angular/core';
import { Subscription, of, catchError } from 'rxjs';
import { SegmentOption } from '../../../../shared/ui/components/tx-segmented/tx-segmented.component';
import { addMonths, todayTunis } from '../../../../shared/ui/util/dates';
import { Section } from '../../../../shared/ui/util/section';
import { ToastService } from '../../../../shared/ui/util/toast.service';
import { CandleInterval } from '../../../market-data/models/market-data.model';
import { WatchlistService } from '../../../market-data/services/watchlist.service';
import {
  BacktestResponse, CompareRequest, RiskLevel, StrategyApiError, StrategyComparisonResponse, StrategyDefinition,
  StrategySignalResponse, StrategyTrade
} from '../../models/strategy.model';
import { StrategyService } from '../../services/strategy.service';

type RangeKey = '6M' | '1Y' | '2Y' | '5Y';
type LabTab = 'backtest' | 'compare';

const RANGE_MONTHS: Record<RangeKey, number> = { '6M': 6, '1Y': 12, '2Y': 24, '5Y': 60 };
const MAX_COMPARE_TICKERS = 5;
const PCT_MAX2 = new Intl.NumberFormat('en-US', { maximumFractionDigits: 2 });

/**
 * Strategy lab: runs the server's backtests and shows the honest numbers — return, benchmark, drawdown,
 * Sharpe, win rate, exposure — plus the signal series. Every value comes from the backend; the charts are
 * simple SVG built from the response.
 */
@Component({
  selector: 'app-strategy-lab',
  templateUrl: './strategy-lab.component.html',
  styleUrls: ['./strategy-lab.component.scss']
})
export class StrategyLabComponent implements OnInit, OnDestroy {
  readonly intervalOptions: SegmentOption[] = [
    { value: 'D1', label: 'Daily' }, { value: 'W1', label: 'Weekly' }, { value: 'H1', label: 'Hourly' }
  ];
  readonly rangeOptions: SegmentOption[] = [
    { value: '6M', label: '6M' }, { value: '1Y', label: '1Y' }, { value: '2Y', label: '2Y' }, { value: '5Y', label: '5Y' }
  ];
  readonly tabOptions: SegmentOption[] = [
    { value: 'backtest', label: 'Backtest' }, { value: 'compare', label: 'Compare all' }
  ];

  ticker = 'TJARI';
  interval: CandleInterval = 'D1';
  range: RangeKey = '1Y';
  capital = 100000;
  code = '';
  params: Record<string, number> = {};
  tab: LabTab = 'backtest';

  catalog: Section<StrategyDefinition[]>;
  backtest: BacktestResponse | null = null;
  signals: StrategySignalResponse | null = null;
  running = false;
  error = '';

  comparison: StrategyComparisonResponse | null = null;
  comparing = false;
  compareError = '';
  openRows = new Set<string>();

  private runSub?: Subscription;
  private compareSub?: Subscription;
  private watchlistTickers: string[] = [];
  private tickerTouched = false;

  constructor(private api: StrategyService, private watchlist: WatchlistService, private toast: ToastService) {
    this.catalog = new Section<StrategyDefinition[]>(toast, list => {
      if (!this.code && list.length) {
        this.code = list[0].code;
        this.resetParams();
        this.run();
      }
    });
  }

  ngOnInit(): void {
    this.catalog.load(() => this.api.catalog());
    this.watchlist.list().pipe(catchError(() => of([]))).subscribe(list => {
      this.watchlistTickers = list.map(i => i.ticker);
      if (!this.tickerTouched && this.watchlistTickers.length) {
        this.ticker = this.watchlistTickers[0];
      }
    });
  }

  ngOnDestroy(): void {
    this.runSub?.unsubscribe();
    this.compareSub?.unsubscribe();
    this.catalog.destroy();
  }

  // ---------------------------------------------------------------- controls

  get definitions(): StrategyDefinition[] { return this.catalog.data ?? []; }
  get definition(): StrategyDefinition | null { return this.definitions.find(d => d.code === this.code) ?? null; }
  get to(): string { return todayTunis(); }

  setTicker(value: string): void { this.ticker = value.trim().toUpperCase(); this.tickerTouched = true; }
  setInterval(value: string): void { this.interval = value as CandleInterval; this.run(); }
  setRange(value: string): void { this.range = value as RangeKey; this.run(); }
  setCapital(value: string): void {
    const n = Number(value);
    if (Number.isFinite(n) && n > 0) this.capital = n;
  }
  setTab(value: string): void { this.tab = value as LabTab; }

  select(code: string): void {
    if (code === this.code && this.backtest) return;
    this.code = code;
    this.resetParams();
    this.run();
  }

  setParam(name: string, raw: string): void {
    const n = Number(raw);
    if (Number.isFinite(n)) this.params[name] = n;
  }

  private resetParams(): void {
    this.params = {};
    for (const p of this.definition?.params ?? []) {
      this.params[p.name] = p.defaultValue;
    }
  }

  private from(): string { return addMonths(this.to, -RANGE_MONTHS[this.range]); }

  // ---------------------------------------------------------------- data

  run(): void {
    if (!this.code || !this.ticker) return;
    const query = {
      ticker: this.ticker, interval: this.interval, from: this.from(), to: this.to,
      initialCapital: this.capital, params: { ...this.params }
    };
    this.running = true;
    this.error = '';
    this.runSub?.unsubscribe();
    this.runSub = new Subscription();

    this.runSub.add(this.api.backtest(this.code, query).subscribe({
      next: r => { this.backtest = r; this.running = false; },
      error: (e: StrategyApiError) => {
        this.running = false;
        this.backtest = null;
        this.error = e.message;
        this.toast.error(e.message);
      }
    }));
    this.runSub.add(this.api.signals(this.code, query).subscribe({
      next: s => { this.signals = s; },
      error: () => { this.signals = null; } // the signals panel is secondary: never blank the backtest for it
    }));
  }

  /** The current ticker plus the watchlist, deduplicated, at most five instruments. */
  comparisonTickers(): string[] {
    const out = new Set<string>();
    if (this.ticker) out.add(this.ticker);
    for (const t of this.watchlistTickers) {
      if (out.size >= MAX_COMPARE_TICKERS) break;
      out.add(t);
    }
    return [...out];
  }

  compareAll(): void {
    if (!this.definitions.length) return;
    const body: CompareRequest = {
      strategies: this.definitions.map(d => d.code),
      tickers: this.comparisonTickers(),
      interval: this.interval,
      from: this.from(),
      to: this.to,
      initialCapital: this.capital,
      paramsByStrategy: { [this.code]: Object.fromEntries(Object.entries(this.params).map(([k, v]) => [k, String(v)])) }
    };
    this.comparing = true;
    this.compareError = '';
    this.compareSub?.unsubscribe();
    this.compareSub = this.api.compare(body).subscribe({
      next: r => { this.comparison = r; this.comparing = false; },
      error: (e: StrategyApiError) => { this.comparing = false; this.compareError = e.message; this.toast.error(e.message); }
    });
  }

  toggleRow(code: string): void {
    if (this.openRows.has(code)) this.openRows.delete(code); else this.openRows.add(code);
  }

  // ---------------------------------------------------------------- presentation

  /** Newest first, capped for the table. */
  get recentTrades(): StrategyTrade[] {
    return [...(this.backtest?.tradeLog ?? [])].reverse().slice(0, 20);
  }

  get signalPoints(): StrategySignalResponse['points'] { return this.signals?.points ?? []; }

  get equityPolyline(): string { return this.line(this.backtest?.equityCurve.map(p => p.equity) ?? []); }

  /** Buy and hold over the same candles: the initial capital scaled by the close series. */
  get benchmarkPolyline(): string {
    const bt = this.backtest;
    if (!bt || bt.equityCurve.length < 2) return '';
    const base = bt.equityCurve[0].close || 1;
    return this.line(bt.equityCurve.map(p => bt.initialCapital * p.close / base));
  }

  get pricePolyline(): string { return this.line(this.signalPoints.map(p => p.close)); }

  get signalMarkers(): { x: number; y: number; kind: string }[] {
    const points = this.signalPoints;
    const geo = this.geometry(points.map(p => p.close));
    if (!geo) return [];
    const out: { x: number; y: number; kind: string }[] = [];
    points.forEach((p, i) => {
      if (p.signal === 'HOLD') return;
      out.push({ x: geo.x(i), y: geo.y(p.close), kind: p.signal });
    });
    return out.slice(-60);
  }

  valueClass(v: number | null | undefined): string {
    return v === null || v === undefined || v === 0 ? '' : v > 0 ? 'pos' : 'neg';
  }

  /** "—" when there was no trade on that side: "0 %" would read like a measured average. */
  pctOrDash(v: number | null | undefined): string {
    return v === null || v === undefined ? '—' : PCT_MAX2.format(v) + ' %';
  }

  riskClass(level: RiskLevel | null | undefined): string {
    return level === 'HIGH' ? 'neg' : level === 'MODERATE' ? 'warn' : level === 'LOW' ? 'pos' : '';
  }

  private line(values: number[]): string {
    const geo = this.geometry(values);
    if (!geo || values.length < 2) return '';
    return values.map((v, i) => `${geo.x(i).toFixed(1)},${geo.y(v).toFixed(1)}`).join(' ');
  }

  /** Maps index/value into the 1000 x 250 drawing box, with a small vertical padding. */
  private geometry(values: number[]): { x: (i: number) => number; y: (v: number) => number } | null {
    if (values.length < 2) return null;
    const min = Math.min(...values);
    const max = Math.max(...values);
    const span = max - min || 1;
    return {
      x: (i: number) => (i / (values.length - 1)) * 1000,
      y: (v: number) => 240 - ((v - min) / span) * 220
    };
  }
}
