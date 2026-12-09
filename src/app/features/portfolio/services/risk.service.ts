import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { ApiClient } from '../../../shared/ui/util/api-client';
import { toPortfolioError } from '../errors/portfolio-error.handler';
import { PortfolioApiError, RiskAnalysisResponse, RiskProfile } from '../models/portfolio.model';

/** Educational risk analysis. The server computes the score and the suggestions; nothing is recomputed here. */
@Injectable({ providedIn: 'root' })
export class RiskService {
  private readonly api: ApiClient<PortfolioApiError>;

  constructor(http: HttpClient) {
    this.api = new ApiClient<PortfolioApiError>(http, `${environment.apiUrl}/portfolio/risk`, toPortfolioError);
  }

  analysis(): Observable<RiskAnalysisResponse> { return this.api.get(''); }
  setProfile(profile: RiskProfile): Observable<RiskAnalysisResponse> { return this.api.put('/profile', { profile }); }
}
