import { Component, Input, OnChanges, OnDestroy, SimpleChanges } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Subject, of, timer } from 'rxjs';
import { catchError, switchMap } from 'rxjs/operators';
import { environment } from '../../../../../environments/environment';

interface Outcome { grossPnl: number; exitFee: number; netPnl: number; }
interface Result { entryFee: number; breakEven: number | null; target: Outcome; stop: Outcome; }
interface Inputs { entry: number; target: number; stop: number; quantity: number; }

@Component({
  selector: 'app-buy-scenario',
  templateUrl: './buy-scenario.component.html',
  styleUrls: ['./buy-scenario.component.scss']
})
export class BuyScenarioComponent implements OnChanges, OnDestroy {
  @Input() ticker = '';
  @Input() quantity = 0;
  @Input() reference: number | null = null;
  expanded = false;
  entry: number | null = null;
  target: number | null = null;
  stop: number | null = null;
  result: Result | null = null;
  message = '';

  private readonly changes = new Subject<Inputs | null>();
  private readonly subscription = this.changes.pipe(switchMap(inputs => inputs
    ? timer(150).pipe(switchMap(() => this.http.post<{data: Result}>(
        environment.apiUrl + '/trading/scenarios/buy', inputs)),
        catchError(() => of(null)))
    : of(null))).subscribe(response => {
      this.result = response?.data ?? null;
      if (response) this.message = '';
      else if (this.message === 'Calculating…') this.message = 'Estimate unavailable. Try again.';
    });

  constructor(private http: HttpClient) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['ticker']) this.expanded = false;
    if (!this.expanded) return;
    if (this.entry == null && this.reference) this.useReference();
    else this.calculate();
  }
  toggle(): void {
    this.expanded = !this.expanded;
    if (this.expanded) this.useReference();
    else this.changes.next(null);
  }
  useReference(): void {
    this.entry = this.reference;
    this.target = this.entry ? Math.round(this.entry * 1100) / 1000 : null;
    this.stop = this.entry ? Math.max(.001, Math.round(this.entry * 950) / 1000) : null;
    this.calculate();
  }
  calculate(): void {
    const {entry, target, stop, quantity} = this;
    this.result = null;
    if (!Number.isSafeInteger(quantity) || quantity < 1 || quantity > 1e9) {
      this.message = 'Enter a whole-share quantity between 1 and 1 billion in the buy ticket.';
    } else if (entry == null || target == null || stop == null ||
        ![entry,target,stop].every(p => p > 0 && p < 1e12 && /^\d+(\.\d{1,3})?$/.test(String(p)))) {
      this.message = 'Enter positive prices with up to three decimal places.';
    } else if (target < entry || stop > entry) {
      this.message = 'Set the target at or above entry and the stop at or below entry.';
    } else {
      this.message = 'Calculating…';
      this.changes.next({entry,target,stop,quantity});
      return;
    }
    this.changes.next(null);
  }
  barWidth(value: number, result: Result): number {
    const largest = Math.max(Math.abs(result.target.netPnl), Math.abs(result.stop.netPnl));
    return largest ? 50 * Math.abs(value) / largest : 0;
  }
  ngOnDestroy(): void { this.subscription.unsubscribe(); }
}
