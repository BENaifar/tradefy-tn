import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, catchError, map, throwError } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { SectionError } from '../../../shared/ui/util/section';

/** Virtual execution engine state (GET /api/trading/status). */
export interface TradingSimulationStatus {
  paused: boolean;
  marketOpen: boolean;
  provider: string;
  virtualOnly: boolean;
  lastPriceFallback: boolean;
  syntheticLiquidity: number;
  maxQuoteAgeSeconds: number;
  changedBy: number | null;
  changedAt: string | null;
}

/** One simulated order as returned by GET /api/trading/admin/orders. */
export interface AdminTradingOrder {
  id: string;
  userId: number;
  ticker: string;
  side: 'BUY' | 'SELL';
  type: 'MARKET' | 'LIMIT' | 'PROTECTION';
  timeInForce: string;
  status: 'PENDING' | 'PARTIALLY_FILLED' | 'FILLED' | 'CANCELLED' | 'EXPIRED' | 'REJECTED';
  quantity: number;
  filledQuantity: number;
  remainingQuantity: number;
  limitPrice: number | null;
  stopPrice: number | null;
  takeProfitPrice: number | null;
  averagePrice: number | null;
  totalFees: number | null;
  createdAt: string;
  updatedAt: string | null;
  expiresAt: string | null;
  reason: string | null;
}

export interface AdminOrderPage {
  content: AdminTradingOrder[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

/**
 * Admin access to the existing Trading API: no new endpoint, only the routes the backend already
 * exposes (status, admin order list, execution pause/resume). The role is enforced by the backend.
 */
@Injectable({ providedIn: 'root' })
export class AdminTradingService {
  private readonly base = `${environment.apiUrl}/trading`;

  constructor(private readonly http: HttpClient) {}

  status(): Observable<TradingSimulationStatus> {
    return this.http.get<{ data: TradingSimulationStatus }>(`${this.base}/status`).pipe(map(r => r.data), catchError(toError));
  }

  orders(page = 0, size = 25): Observable<AdminOrderPage> {
    return this.http.get<{ data: AdminOrderPage }>(`${this.base}/admin/orders`, { params: { page, size } })
      .pipe(map(r => r.data), catchError(toError));
  }

  setPaused(paused: boolean): Observable<TradingSimulationStatus> {
    return this.http.patch<{ data: TradingSimulationStatus }>(`${this.base}/admin/execution`, { paused })
      .pipe(map(r => r.data), catchError(toError));
  }
}

function toError(e: unknown): Observable<never> {
  const err = e as HttpErrorResponse;
  const message = err?.error?.message || (err?.status === 0 ? 'Server unreachable.' : 'Trading request failed.');
  return throwError(() => ({ status: err?.status, message } as SectionError));
}
