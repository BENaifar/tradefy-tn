import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, shareReplay } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { ApiClient, Params } from '../../../shared/ui/util/api-client';
import { toStrategyError } from '../errors/strategy-error.handler';
import {
  BacktestResponse, CompareRequest, StrategyApiError, StrategyComparisonResponse, StrategyDefinition,
  StrategyQuery, StrategySignalResponse
} from '../models/strategy.model';

/**
 * Routes: GET /api/strategies, /{code}/signals, /{code}/backtest and POST /api/strategies/compare.
 * Every figure is computed by the backend from stored candles; nothing is recomputed or simulated here.
 */
@Injectable({ providedIn: 'root' })
export class StrategyService {
  private readonly api: ApiClient<StrategyApiError>;
  private catalog$?: Observable<StrategyDefinition[]>;

  constructor(http: HttpClient) {
    this.api = new ApiClient<StrategyApiError>(http, `${environment.apiUrl}/strategies`, toStrategyError);
  }

  /** Loaded once and shared; a failed load is not cached. */
  catalog(): Observable<StrategyDefinition[]> {
    if (!this.catalog$) {
      this.catalog$ = this.api.get<StrategyDefinition[]>('').pipe(shareReplay(1));
    }
    return this.catalog$;
  }

  resetCatalog(): void { this.catalog$ = undefined; }

  signals(code: string, q: StrategyQuery): Observable<StrategySignalResponse> {
    return this.api.get(`/${encodeURIComponent(code)}/signals`, this.params(q));
  }

  backtest(code: string, q: StrategyQuery): Observable<BacktestResponse> {
    return this.api.get(`/${encodeURIComponent(code)}/backtest`, this.params(q));
  }

  compare(body: CompareRequest): Observable<StrategyComparisonResponse> {
    return this.api.post('/compare', body);
  }

  /** Strategy parameters travel with the `p_` prefix the controller expects. */
  private params(q: StrategyQuery): Params {
    const params: Params = { ticker: q.ticker, interval: q.interval, from: q.from, to: q.to, initialCapital: q.initialCapital };
    for (const [k, v] of Object.entries(q.params ?? {})) {
      params[`p_${k}`] = v;
    }
    return params;
  }
}
