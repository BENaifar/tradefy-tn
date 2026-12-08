import { Component, OnInit, inject } from '@angular/core';
import { NiveauAlerte, RiskDesk, RiskReserveYear } from '../models/actuarial.models';
import { ActuarialService, messageErreur } from '../services/actuarial.service';

const STATUTS: Record<RiskDesk['statut'], string> = {
  CRITIQUE: 'Situation critique',
  ATTENTION: 'À surveiller',
  OK: 'Situation saine',
  VIDE: 'Aucune donnée',
};

@Component({
  selector: 'app-risk-desk',
  templateUrl: './risk-desk.component.html',
  styles: [
    `
      .statut { display: inline-flex; align-items: center; gap: 8px; }
      .statut i { width: 10px; height: 10px; border-radius: 50%; background: #9ca3af; display: inline-block; }
      .statut.CRITIQUE i { background: #f87171; }
      .statut.ATTENTION i { background: #fbbf24; }
      .statut.OK i { background: #4ade80; }
      .head-actions { display: flex; align-items: center; gap: 12px; }
      .alertes { display: flex; flex-direction: column; gap: 10px; margin-top: 6px; }
      .alerte { display: grid; grid-template-columns: 104px 1fr; gap: 16px; align-items: start; padding: 14px 16px;
        border: 1px solid rgba(255, 255, 255, 0.08); border-left-width: 3px; border-radius: 12px; }
      .alerte.CRITIQUE { border-left-color: #f87171; background: rgba(248, 113, 113, 0.05); }
      .alerte.ATTENTION { border-left-color: #fbbf24; background: rgba(251, 191, 36, 0.04); }
      .alerte.INFO { border-left-color: #60a5fa; }
      .alerte.OK { border-left-color: #4ade80; }
      .niveau { font-family: ui-monospace, monospace; font-size: 11px; letter-spacing: 0.08em; padding-top: 2px; }
      .niveau.CRITIQUE { color: #f87171; }
      .niveau.ATTENTION { color: #fbbf24; }
      .niveau.INFO { color: #60a5fa; }
      .niveau.OK { color: #4ade80; }
      .alerte b { display: block; margin-bottom: 4px; }
      .alerte p { margin: 0; opacity: 0.75; line-height: 1.5; }
      .liens { display: flex; gap: 12px; flex-wrap: wrap; margin-top: 14px; }
      .liens a { text-decoration: underline; }
      @media (max-width: 720px) { .alerte { grid-template-columns: 1fr; gap: 6px; } }
    `,
  ],
})
export class RiskDeskComponent implements OnInit {
  private service = inject(ActuarialService);

  data: RiskDesk | null = null;
  loading = false;
  error: string | null = null;

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.loading = true;
    this.error = null;
    this.service.riskDesk().subscribe({
      next: (d) => {
        this.data = d;
        this.loading = false;
      },
      error: (e) => {
        this.error = messageErreur(e);
        this.loading = false;
      },
    });
  }

  get statutLabel(): string {
    return this.data ? STATUTS[this.data.statut] : '';
  }

  niveauLabel(n: NiveauAlerte): string {
    return { CRITIQUE: 'CRITIQUE', ATTENTION: 'ATTENTION', INFO: 'INFO', OK: 'OK' }[n];
  }

  /** Largeur de la barre de réserve : 100 % = la plus grosse réserve par année. */
  barPct(a: RiskReserveYear): number {
    const max = Math.max(...(this.data?.provisionnement?.parAnnee ?? []).map((y) => y.reserve), 1);
    return (a.reserve / max) * 100;
  }

  devise(): string {
    const d = this.data?.portefeuille?.devise;
    return !d || d === 'EUR' ? '€' : d;
  }
}
