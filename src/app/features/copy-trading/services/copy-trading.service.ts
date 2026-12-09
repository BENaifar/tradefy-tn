import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { ApiClient } from '../../../shared/ui/util/api-client';
import { toCopyError } from '../errors/copy-error.handler';
import {
  CopyApiError, CopyOffer, CreateSubscriptionRequest, FollowerFeeSummary, MasterEarnings, MasterProfile,
  MasterTraderSummary, OfferStatus, SubscriptionResponse, UpdateMasterProfileRequest, UpdateSubscriptionRequest
} from '../models/copy-trading.model';

/**
 * Routes under /api/copy. The follower's Copy/Reject decision is sent by id only: the backend recomputes the
 * price, quantity and limits, and never executes anything without that explicit call.
 */
@Injectable({ providedIn: 'root' })
export class CopyTradingService {
  private readonly api: ApiClient<CopyApiError>;

  constructor(http: HttpClient) {
    this.api = new ApiClient<CopyApiError>(http, `${environment.apiUrl}/copy`, toCopyError);
  }

  masters(): Observable<MasterTraderSummary[]> { return this.api.get('/masters'); }

  subscriptions(): Observable<SubscriptionResponse[]> { return this.api.get('/subscriptions'); }

  subscribe(body: CreateSubscriptionRequest): Observable<SubscriptionResponse> {
    return this.api.post('/subscriptions', body);
  }

  updateSubscription(id: number, body: UpdateSubscriptionRequest): Observable<SubscriptionResponse> {
    return this.api.put(`/subscriptions/${id}`, body);
  }

  unsubscribe(id: number): Observable<void> { return this.api.delete(`/subscriptions/${id}`); }

  offers(status?: OfferStatus): Observable<CopyOffer[]> { return this.api.get('/offers', { status }); }

  pendingCount(): Observable<{ pending: number }> { return this.api.get('/offers/pending-count'); }

  accept(id: number): Observable<CopyOffer> { return this.api.post(`/offers/${id}/accept`); }

  reject(id: number): Observable<CopyOffer> { return this.api.post(`/offers/${id}/reject`); }

  fees(): Observable<FollowerFeeSummary[]> { return this.api.get('/fees'); }

  masterProfile(): Observable<MasterProfile> { return this.api.get('/master/profile'); }

  updateMasterProfile(body: UpdateMasterProfileRequest): Observable<MasterProfile> {
    return this.api.put('/master/profile', body);
  }

  earnings(): Observable<MasterEarnings> { return this.api.get('/master/earnings'); }
}
