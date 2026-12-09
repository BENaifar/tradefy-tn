import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, Input, OnInit } from '@angular/core';
import { Observable, catchError, map, of, timeout } from 'rxjs';
import { environment } from '../../../../../environments/environment';

interface Outlook {
  ticker: string;
  label: 'High' | 'Normal' | null;
  asOf: string | null;
}

@Component({
  selector: 'app-volatility-outlook',
  standalone: true,
  imports: [CommonModule],
  template: `
    <section aria-label="5-Day Volatility Outlook">
      <strong>5-Day Volatility Outlook · {{ ticker }}</strong>
      <div *ngIf="outlook$ | async as outlook; else loading" role="status">
        <ng-container *ngIf="outlook.label; else unavailable">
          <p><strong>{{ outlook.label }}</strong> · Last real close: {{ outlook.asOf }}</p>
          <p>Historical outlook for the five trading sessions after this date.
            High means the model expects volatility above the stock’s training threshold.</p>
        </ng-container>
        <ng-template #unavailable>
          <p>Outlook unavailable.</p>
          <button type="button" class="tx-btn" *ngIf="!demo$" (click)="showDemo()">Show historical AAPL demo</button>
        </ng-template>
      </div>
      <ng-template #loading><p role="status">Loading outlook…</p></ng-template>
      <section *ngIf="demo$" aria-label="Historical AAPL demo">
        <strong>Historical demo · Apple (AAPL)</strong>
        <div *ngIf="demo$ | async as demo; else loading" role="status">
          <ng-container *ngIf="demo.label; else unavailableDemo">
            <p><strong>{{ demo.label }}</strong> · Last real close: {{ demo.asOf }}</p>
            <p>Applies to AAPL for the five trading sessions after {{ demo.asOf }}.
              High means the model expects volatility above AAPL’s training threshold.</p>
          </ng-container>
          <ng-template #unavailableDemo><p>Outlook unavailable.</p></ng-template>
        </div>
      </section>
    </section>
  `
})
export class VolatilityOutlookComponent implements OnInit {
  @Input({ required: true }) ticker!: string;
  outlook$!: Observable<Outlook>;
  demo$?: Observable<Outlook>;

  constructor(private readonly http: HttpClient) {}

  ngOnInit(): void {
    this.outlook$ = this.load(this.ticker);
  }

  showDemo(): void {
    this.demo$ = this.load('AAPL');
  }

  private load(ticker: string): Observable<Outlook> {
    return this.http.get<{ data: Outlook }>(environment.apiUrl + '/trading/outlook', { params: { ticker } }).pipe(
      timeout(2000),
      map(({ data }) => data),
      catchError(() => of({ ticker, label: null, asOf: null }))
    );
  }
}
