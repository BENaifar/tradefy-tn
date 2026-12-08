import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { ACTUARIAL_API_URL } from '../actuarial.config';
import {
  AdminStats,
  Metadata,
  ModelMetrics,
  PageResponse,
  PortfolioRequest,
  PortfolioSimulation,
  PremiumSimulation,
  PremiumSimulationRequest,
  ReserveInvestment,
  ReserveInvestmentRequest,
  RiskDesk,
  Situation,
  StressResponse,
  StressScenarioInput,
  Profile,
  Product,
  ProductUpdate,
  ReserveHistoryItem,
  ReserveRequest,
  ReserveSimulation,
  ShapExplanation,
  TriangleData,
} from '../models/actuarial.models';

@Injectable({ providedIn: 'root' })
export class ActuarialService {
  private readonly api = ACTUARIAL_API_URL;

  constructor(private http: HttpClient) {}

  metadata(): Observable<Metadata> {
    return this.http.get<Metadata>(`${this.api}/metadata`);
  }

  products(): Observable<Product[]> {
    return this.http.get<Product[]>(`${this.api}/products`);
  }

  simulatePremium(request: PremiumSimulationRequest): Observable<PremiumSimulation> {
    return this.http.post<PremiumSimulation>(`${this.api}/premium/simulate`, request);
  }

  explain(profile: Profile): Observable<ShapExplanation> {
    return this.http.post<ShapExplanation>(`${this.api}/explain`, profile);
  }

  simulatePortfolio(request: PortfolioRequest): Observable<PortfolioSimulation> {
    return this.http.post<PortfolioSimulation>(`${this.api}/portfolio/simulate`, request);
  }

  investReserves(request: ReserveInvestmentRequest): Observable<ReserveInvestment> {
    return this.http.post<ReserveInvestment>(`${this.api}/reserves/invest`, request);
  }

  reserveInvestment(): Observable<{ investissement: ReserveInvestment | null }> {
    return this.http.get<{ investissement: ReserveInvestment | null }>(`${this.api}/reserves/investment`);
  }

  adminStats(): Observable<AdminStats> {
    return this.http.get<AdminStats>(`${this.api}/admin/stats`);
  }

  situation(): Observable<Situation> {
    return this.http.get<Situation>(`${this.api}/situation`);
  }

  stress(scenarios: StressScenarioInput[]): Observable<StressResponse> {
    return this.http.post<StressResponse>(`${this.api}/stress`, { scenarios });
  }

  riskDesk(): Observable<RiskDesk> {
    return this.http.get<RiskDesk>(`${this.api}/risk-desk`);
  }

  triangleDemo(): Observable<TriangleData> {
    return this.http.get<TriangleData>(`${this.api}/reserve/demo`);
  }

  simulateReserve(request: ReserveRequest): Observable<ReserveSimulation> {
    return this.http.post<ReserveSimulation>(`${this.api}/reserve/simulate`, request);
  }

  premiumHistory(page: number, size: number): Observable<PageResponse<PremiumSimulation>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<PageResponse<PremiumSimulation>>(`${this.api}/simulations`, { params });
  }

  reserveHistory(page: number, size: number): Observable<PageResponse<ReserveHistoryItem>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<PageResponse<ReserveHistoryItem>>(`${this.api}/reserve/simulations`, { params });
  }

  compareModels(): Observable<ModelMetrics> {
    return this.http.get<ModelMetrics>(`${this.api}/models/compare`);
  }

  adminProducts(): Observable<Product[]> {
    return this.http.get<Product[]>(`${this.api}/admin/products`);
  }

  updateProduct(id: number, update: ProductUpdate): Observable<Product> {
    return this.http.put<Product>(`${this.api}/admin/products/${id}`, update);
  }
  
}

/** Message lisible à partir d'une erreur HTTP (format d'erreur du backend Spring Boot). */
export function messageErreur(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) {
      return 'Server unreachable. Check that the Tradefy backend (Spring Boot) is running.';
    }
    const message = err.error && typeof err.error === 'object' ? err.error.message : null;
    if (typeof message === 'string' && message.length > 0) {
      return message;
    }
    if (err.status === 403) {
      return 'Access denied for your role.';
    }
    if (err.status === 401) {
      return 'Session expired, please sign in again.';
    }
    return `Error ${err.status}.`;
  }
  return 'Unexpected error.';
  
}
