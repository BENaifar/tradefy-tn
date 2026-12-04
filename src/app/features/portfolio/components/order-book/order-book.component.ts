import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, EventEmitter, Input, OnChanges, OnDestroy, Output } from '@angular/core';
import { Subject, catchError, map, of, switchMap, tap, timer } from 'rxjs';
import { environment } from '../../../../../environments/environment';

interface Level { price: number; quantity: number; mine: number; }
interface Book { ticker: string; last: number; bids: Level[]; asks: Level[]; }

/** Buy and sell offers by price. Clicking a price copies it to the order as a limit price. */
@Component({
  selector: 'app-order-book',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './order-book.component.html',
  styleUrls: ['./order-book.component.scss']
})
export class OrderBookComponent implements OnChanges, OnDestroy {
  @Input({ required: true }) ticker!: string;
  @Output() pricePicked = new EventEmitter<number>();
  book: Book | null = null;
  asks: Level[] = []; // highest first, so the best ask sits next to the spread
  spread: number | null = null;
  failed = false;
  private largest = 1;

  private readonly tickers = new Subject<string>();
  private readonly subscription = this.tickers.pipe(
    tap(() => this.show(null)),
    switchMap(ticker => timer(0, 5000).pipe(switchMap(() =>
      this.http.get<{ data: Book }>(`${environment.apiUrl}/trading/book/${encodeURIComponent(ticker)}`).pipe(
        map(({ data }) => data), catchError(() => of(null))))))
  ).subscribe(book => { this.show(book); this.failed = !book; });

  constructor(private readonly http: HttpClient) {}

  ngOnChanges(): void { this.tickers.next(this.ticker); }
  ngOnDestroy(): void { this.subscription.unsubscribe(); }

  width(level: Level): number { return 100 * Math.max(level.quantity, level.mine) / this.largest; }

  private show(book: Book | null): void {
    this.failed = false;
    this.book = book;
    this.asks = book ? [...book.asks].reverse() : [];
    this.spread = book?.asks.length && book.bids.length ? book.asks[0].price - book.bids[0].price : null;
    this.largest = Math.max(1, ...[...this.asks, ...(book?.bids ?? [])].map(l => Math.max(l.quantity, l.mine)));
  }
}
