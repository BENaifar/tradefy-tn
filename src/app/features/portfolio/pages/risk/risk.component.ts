import { Component, OnDestroy, OnInit } from '@angular/core';
import { DonutSlice } from '../../../../shared/ui/components/tx-donut/tx-donut.component';
import { SegmentOption } from '../../../../shared/ui/components/tx-segmented/tx-segmented.component';
import { PORTFOLIO_TABS } from '../../../../shared/ui/util/module-tabs';
import { Section } from '../../../../shared/ui/util/section';
import { ToastService } from '../../../../shared/ui/util/toast.service';
import { TradeTicketService } from '../../../../shared/ui/util/trade-ticket.service';
import { PortfolioApiError, RiskAnalysisResponse, RiskLevel, RiskProfile, RiskRecommendation } from '../../models/portfolio.model';
import { RiskService } from '../../services/risk.service';

/** What each profile means, shown under the selector. */
export const PROFILE_TEXT: Record<RiskProfile, string> = {
  CONSERVATIVE: 'Protect capital first. Many small positions, a solid cash buffer and low tolerance for big swings.',
  BALANCED: 'A middle path: reasonable diversification, some cash, and moderate ups and downs.',
  DYNAMIC: 'Accept larger swings for higher potential returns: fewer, bigger positions and little cash.'
};

export function levelText(level: RiskLevel): string {
  return level === 'LOW' ? 'Low risk' : level === 'MODERATE' ? 'Moderate risk' : 'High risk';
}

/**
 * Educational risk page: the user picks a profile, the server scores the virtual portfolio (0–100) and
 * proposes rule-based adjustments. Every number comes from the server; nothing is ever traded automatically.
 */
@Component({
  selector: 'app-risk',
  templateUrl: './risk.component.html',
  styleUrls: ['./risk.component.scss']
})
export class RiskComponent implements OnInit, OnDestroy {
  readonly tabs = PORTFOLIO_TABS;
  readonly profileOptions: SegmentOption[] = [
    { value: 'CONSERVATIVE', label: 'Conservative' }, { value: 'BALANCED', label: 'Balanced' }, { value: 'DYNAMIC', label: 'Dynamic' }
  ];
  readonly profileText = PROFILE_TEXT;
  readonly levelText = levelText;
  risk: Section<RiskAnalysisResponse>;
  saving = false;
  sectorSlices: DonutSlice[] = [];

  constructor(private service: RiskService, private toast: ToastService, private ticket: TradeTicketService) {
    this.risk = new Section<RiskAnalysisResponse>(toast, d => this.onData(d));
  }

  ngOnInit(): void { this.load(); }
  ngOnDestroy(): void { this.risk.destroy(); }

  load(): void { this.risk.load(() => this.service.analysis(), true); }

  setProfile(value: string): void {
    const profile = value as RiskProfile;
    if (this.saving || profile === this.risk.data?.profile && this.risk.data?.profileSelected) return;
    this.saving = true;
    this.service.setProfile(profile).subscribe({
      next: d => { this.saving = false; this.risk.data = d; this.onData(d); this.toast.success('Risk profile saved'); },
      error: (e: PortfolioApiError) => { this.saving = false; this.toast.error(e.message); }
    });
  }

  /** Opens the trade ticket for the user to decide; the suggestion itself is never executed. */
  act(r: RiskRecommendation): void {
    if (r.ticker) this.ticket.open({ ticker: r.ticker, side: r.code === 'MAX_POSITION' ? 'SELL' : undefined });
  }

  scoreClass(score: number | null): string {
    if (score === null) return '';
    return score < 35 ? 'low' : score < 65 ? 'mid' : 'high';
  }

  private onData(d: RiskAnalysisResponse): void {
    const slices: DonutSlice[] = d.sectors.map(s => ({ label: s.sector, value: s.weightPct, pct: s.weightPct }));
    if (d.cashPct > 0) slices.push({ label: 'Cash', value: d.cashPct, pct: d.cashPct, hatched: true });
    this.sectorSlices = slices;
  }
}
