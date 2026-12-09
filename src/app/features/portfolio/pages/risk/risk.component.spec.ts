import { DecimalPipe, TitleCasePipe } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { MoneyPipe } from '../../../../shared/ui/pipes/tx-pipes';
import { ToastService } from '../../../../shared/ui/util/toast.service';
import { TradeTicketService } from '../../../../shared/ui/util/trade-ticket.service';
import { PortfolioApiError, RiskAnalysisResponse } from '../../models/portfolio.model';
import { RiskService } from '../../services/risk.service';
import { RiskComponent, levelText } from './risk.component';

function analysis(over: Partial<RiskAnalysisResponse> = {}): RiskAnalysisResponse {
  return {
    profile: 'BALANCED', profileSelected: false, score: 88.2, level: 'HIGH', profileMaxScore: 60, fitsProfile: false,
    totalValue: 99806, cashPct: 51.4, investedPct: 48.6, holdingsCount: 1,
    components: [
      { code: 'CONCENTRATION', label: 'Position concentration', score: 100, weightPct: 46.2, available: true, value: 1,
        unit: 'effective holdings', explanation: 'How evenly…', detail: '1 position(s)…' },
      { code: 'DRAWDOWN', label: 'Past drawdown', score: null, weightPct: 0, available: false, value: null,
        unit: '%', explanation: 'The largest fall…', detail: 'Needs daily snapshots…' }
    ],
    sectors: [{ sector: 'Banques', weightPct: 48.6 }],
    holdings: [{ ticker: 'TJARI', sector: 'Banques', lastPrice: 48.5, marketValue: 48500, weightPct: 48.6, volatilityPct: null, simulatedHistory: false }],
    recommendations: [{ code: 'MAX_POSITION', severity: 'WARNING', title: 'TJARI is 48.6 % of your portfolio',
      message: 'A Balanced profile keeps…', ticker: 'TJARI', sector: null, suggestion: 'Selling about 486 shares…' }],
    limits: { maxScore: 60, maxPositionPct: 25, maxSectorPct: 40, minHoldings: 5, minCashPct: 10, maxHoldingVolatilityPct: 35 },
    disclaimer: 'Educational tool. … does not predict future performance …', asOf: '2026-11-19T10:00:00Z',
    ...over
  };
}

describe('RiskComponent', () => {
  let fixture: ComponentFixture<RiskComponent>;
  let c: RiskComponent;
  let service: jasmine.SpyObj<RiskService>;
  let toast: jasmine.SpyObj<ToastService>;
  let ticket: jasmine.SpyObj<TradeTicketService>;
  const text = (): string => (fixture.nativeElement as HTMLElement).textContent ?? '';

  beforeEach(() => {
    service = jasmine.createSpyObj<RiskService>('RiskService', ['analysis', 'setProfile']);
    service.analysis.and.returnValue(of(analysis()));
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'reportError']);
    ticket = jasmine.createSpyObj<TradeTicketService>('TradeTicketService', ['open']);
    TestBed.configureTestingModule({
      declarations: [RiskComponent, MoneyPipe],
      providers: [
        DecimalPipe, TitleCasePipe,
        { provide: RiskService, useValue: service },
        { provide: ToastService, useValue: toast },
        { provide: TradeTicketService, useValue: ticket }
      ],
      schemas: [NO_ERRORS_SCHEMA]
    });
    fixture = TestBed.createComponent(RiskComponent);
    c = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('shows the disclaimer, the suggestions and which indicators are unavailable', () => {
    expect(text()).toContain('does not predict future performance');
    expect(text()).toContain('TJARI is 48.6 % of your portfolio');
    expect(text()).toContain('Selling about 486 shares');
    expect(text()).toContain('Not available');
    expect(text()).toContain('You have not chosen a profile yet');
  });

  it('builds the sector donut with cash as its own slice', () => {
    expect(c.sectorSlices.map(s => s.label)).toEqual(['Banques', 'Cash']);
  });

  it('saves a new profile and shows the analysis the server returns', () => {
    service.setProfile.and.returnValue(of(analysis({ profile: 'DYNAMIC', profileSelected: true, profileMaxScore: 80 })));
    c.setProfile('DYNAMIC');
    fixture.detectChanges();
    expect(service.setProfile).toHaveBeenCalledWith('DYNAMIC');
    expect(c.risk.data?.profile).toBe('DYNAMIC');
    expect(text()).not.toContain('You have not chosen a profile yet');
    expect(toast.success).toHaveBeenCalled();
  });

  it('reports a failed profile save and keeps the previous analysis', () => {
    const err: PortfolioApiError = { kind: 'server', status: 500, message: 'The portfolio server had a problem.', fieldErrors: {}, path: '' };
    service.setProfile.and.returnValue(throwError(() => err));
    c.setProfile('CONSERVATIVE');
    expect(toast.error).toHaveBeenCalledWith('The portfolio server had a problem.');
    expect(c.risk.data?.profile).toBe('BALANCED');
    expect(c.saving).toBeFalse();
  });

  it('only opens the trade ticket for the user to decide; it never trades by itself', () => {
    c.act(c.risk.data!.recommendations[0]);
    expect(ticket.open).toHaveBeenCalledWith({ ticker: 'TJARI', side: 'SELL' });
  });

  it('labels risk levels in plain words', () => {
    expect(levelText('LOW')).toBe('Low risk');
    expect(levelText('MODERATE')).toBe('Moderate risk');
    expect(levelText('HIGH')).toBe('High risk');
  });
});
