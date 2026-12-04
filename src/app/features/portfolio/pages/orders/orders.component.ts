import { Component, OnDestroy, OnInit } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom, forkJoin, Observable } from 'rxjs';
import { environment } from '../../../../../environments/environment';
import { PortfolioStore } from '../../services/portfolio.store';
import { TradeTicketService } from '../../../../shared/ui/util/trade-ticket.service';
import { AuthService } from '../../../../core/services/auth.service';
import { toPortfolioError } from '../../errors/portfolio-error.handler';

interface Order {
  id: string; ticker: string; side: string; type: string; status: string;
  quantity: number; remainingQuantity: number; filledQuantity: number; timeInForce: string;
  createdAt: string; averagePrice: number | null; totalFees: number;
  limitPrice: number | null; stopPrice: number | null; takeProfitPrice: number | null;
}
interface Fill { id: string; quantity: number; price: number; fee: number; executedAt: string; }
interface Event { id: number; at: string; status: string; reason: string; }
interface Page<T> { content: T[]; totalPages: number; totalElements: number; }
interface Status { paused: boolean; marketOpen: boolean; provider: string; }
interface Response<T> { data: T; }

@Component({
  selector: 'app-orders', templateUrl: './orders.component.html',
  styleUrls: ['./orders.component.scss']
})
export class OrdersComponent implements OnInit, OnDestroy {
  private readonly api = environment.apiUrl + '/trading';
  orders: Order[] = [];
  status?: Status;
  selected?: Order;
  fills: Fill[] = [];
  events: Event[] = [];
  fillPages = 1;
  eventPages = 1;
  fillTotal = 0;
  eventTotal = 0;
  inspectorCurrent = false;
  filter = '';
  tickerFilter = '';
  sideFilter = '';
  since = '';
  until = '';
  autoRefresh = true;
  updated?: Date;
  total = 0;
  private applied: Record<string, string> = {};
  readonly statuses = ['PENDING', 'PARTIALLY_FILLED', 'FILLED', 'CANCELLED', 'EXPIRED', 'REJECTED'];
  page = 0;
  pages = 0;
  busy = false;
  error = '';
  message = '';
  editing?: Order;
  formOpen = false;
  ticker = '';
  quantity = 1;
  stop: number | null = null;
  take: number | null = null;
  limit: number | null = null;
  private retryBody = '';
  private retryKey = '';
  private timer?: ReturnType<typeof setInterval>;

  constructor(private http: HttpClient, public auth: AuthService, public portfolio: PortfolioStore, public ticket: TradeTicketService) {}
  ngOnInit(): void {
    this.refresh();
    this.timer = setInterval(() => { if (this.autoRefresh && !this.formOpen && !document.hidden && !this.ticket.isOpen) this.refresh(); }, 15000);
  }
  ngOnDestroy(): void { clearInterval(this.timer); }

  private async run(task: () => Promise<void>): Promise<void> {
    if (this.busy) return;
    this.busy = true;
    this.error = '';
    try { await task(); } catch (err) { this.error = toPortfolioError(err).message; }
    finally { this.busy = false; }
  }
  private async load(page: number): Promise<void> {
    const params = {page, size: 20, ...this.applied};
    const [orders, status] = await firstValueFrom(forkJoin([
      this.http.get<Response<Page<Order>>>(this.api + '/orders', {params}),
      this.http.get<Response<Status>>(this.api + '/status')
    ]));
    this.orders = orders.data.content;
    this.total = orders.data.totalElements;
    this.updated = new Date();
    this.pages = orders.data.totalPages;
    this.page = page;
    this.status = status.data;
  }
  refresh(page = this.page): void { void this.run(async () => {
    this.portfolio.refresh();
    if (this.selected) await this.readDetails(this.selected);
    await this.load(page);
  }); }
  applyFilters(): void {
    if (this.busy) return;
    if (this.since && this.until && this.since > this.until) {
      this.error = 'The end date must be on or after the start date.';
      return;
    }
    this.applied = {};
    if (this.filter) this.applied['status'] = this.filter;
    if (this.sideFilter) this.applied['side'] = this.sideFilter;
    if (this.tickerFilter.trim()) this.applied['ticker'] = this.tickerFilter.trim().toUpperCase();
    if (this.since) this.applied['from'] = new Date(this.since + 'T00:00:00').toISOString();
    if (this.until) this.applied['to'] = new Date(this.until + 'T23:59:59.999').toISOString();
    this.refresh(0);
  }
  resetFilters(): void {
    this.tickerFilter = this.sideFilter = this.filter = this.since = this.until = '';
    this.applyFilters();
  }
  exportPage(): void {
    if (!this.orders.length) return;
    const rows = [['Order ID','Created','Ticker','Side','Type','Status','Requested','Filled','Average price (TND)','Fees (TND)'],
      ...this.orders.map(o => [o.id,o.createdAt,o.ticker,o.side,o.type,o.status,o.quantity,o.filledQuantity,o.averagePrice,o.totalFees])];
    const csv = rows.map(row => row.map(value => {
      const text = String(value ?? '');
      const safe = /^[=+@\-\t\r]/.test(text) ? "'" + text : text;
      return '"' + safe.replace(/"/g, '""') + '"';
    }).join(',')).join('\r\n');
    const href = URL.createObjectURL(new Blob([csv], {type: 'text/csv;charset=utf-8'}));
    const link = document.createElement('a');
    link.href = href;
    link.download = 'tradefy-orders-page-' + (this.page + 1) + '.csv';
    link.click();
    setTimeout(() => URL.revokeObjectURL(href), 1000);
  }
  active(o: Order): boolean { return ['PENDING','PARTIALLY_FILLED'].includes(o.status); }
  details(o: Order): void {
    this.selected = o;
    this.fills = [];
    this.events = [];
    this.fillTotal = this.eventTotal = 0;
    this.fillPages = this.eventPages = 1;
    void this.run(() => this.readDetails(o));
  }

  moreHistory(kind: 'fills' | 'events'): void {
    const order = this.selected;
    if (!order) return;
    void this.run(() => this.readDetails(order, this.fillPages + Number(kind === 'fills'),
      this.eventPages + Number(kind === 'events')));
  }

  private async readDetails(order: Order, fillPages = this.fillPages, eventPages = this.eventPages): Promise<void> {
    this.inspectorCurrent = false;
    const url = this.api + '/orders/' + order.id;
    const history = <T>(endpoint: string, count: number) => Promise.all(
      Array.from({length: count}, (_, page) => firstValueFrom(this.http.get<Response<Page<T>>>(
        url + endpoint, {params: {page, size: 25}})).then(r => r.data)));
    const [fills, events, current] = await Promise.all([
      history<Fill>('/executions', fillPages), history<Event>('/timeline', eventPages),
      firstValueFrom(this.http.get<Response<Order>>(url))
    ]);
    if (this.selected?.id !== order.id) return;
    this.selected = current.data;
    this.fills = [...new Map(fills.flatMap(p => p.content).map(f => [f.id, f])).values()];
    this.events = [...new Map(events.flatMap(p => p.content).map(e => [e.id, e])).values()];
    this.fillTotal = fills[0].totalElements;
    this.eventTotal = events[0].totalElements;
    this.fillPages = fillPages;
    this.eventPages = eventPages;
    this.inspectorCurrent = true;
  }
  private async mutate(request: Observable<Response<Order>>): Promise<void> {
    const {data} = await firstValueFrom(request);
    const previousId = this.formOpen ? this.editing?.id : this.selected?.id;
    this.orders = this.orders.map(row => row.id === (previousId ?? data.id) ? data : row);
    this.message = data.ticker + ' · ' + data.status;
    this.formOpen = false; this.selected = undefined; this.retryBody = '';
    this.portfolio.refresh();
    try {
      await this.load(0);
    } catch {
      this.error = 'Order update saved. Refresh the list to see the latest orders.';
    }
  }
  cancel(o: Order): void {
    void this.run(() => this.mutate(o.type === 'PROTECTION'
      ? this.http.delete<Response<Order>>(this.api + '/protections/' + o.id)
      : this.http.post<Response<Order>>(this.api + '/orders/' + o.id + '/cancel', {})));
  }
  edit(o?: Order): void {
    this.editing = o; this.ticker = o?.ticker ?? ''; this.quantity = o ? (o.type === 'PROTECTION' ? o.quantity : o.remainingQuantity) : 1;
    this.limit = o?.limitPrice ?? null; this.stop = o?.stopPrice ?? null; this.take = o?.takeProfitPrice ?? null;
    this.formOpen = true; this.retryBody = '';
  }
  save(): void {
    const order = this.editing;
    const protection = !order || order.type === 'PROTECTION';
    const body = protection
      ? {ticker: this.ticker.trim().toUpperCase(), quantity: this.quantity, stopPrice: this.stop, takeProfitPrice: this.take}
      : {ticker: order.ticker, quantity: this.quantity, side: order.side, type: order.type,
          limitPrice: this.limit, timeInForce: order.timeInForce};
    const fingerprint = JSON.stringify([order?.id, body]);
    if (this.retryBody !== fingerprint) { this.retryBody = fingerprint; this.retryKey = crypto.randomUUID(); }
    const options = {headers: {'Idempotency-Key': this.retryKey}};
    void this.run(() => this.mutate(protection && order
      ? this.http.patch<Response<Order>>(this.api + '/protections/' + order.id, body)
      : this.http.post<Response<Order>>(this.api + (order ? '/orders/' + order.id + '/replace' : '/protections'), body, options)));
  }
  toggleExecution(): void {
    void this.run(async () => {
      await firstValueFrom(this.http.patch(this.api + '/admin/execution', {paused: !this.status?.paused}));
      await this.load(this.page);
    });
  }
}
