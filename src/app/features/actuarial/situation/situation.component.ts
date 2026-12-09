import { Component, OnInit, inject } from '@angular/core';
import { NiveauAlerte, Situation } from '../models/actuarial.models';
import { ActuarialService, messageErreur } from '../services/actuarial.service';

/** Display labels of the alert levels (the codes stay those of the API). */
const NIVEAUX: Record<NiveauAlerte, string> = {
  CRITIQUE: 'CRITICAL',
  ATTENTION: 'WARNING',
  INFO: 'INFO',
  OK: 'OK',
};

const STATUTS: Record<Situation['statut'], string> = {
  CRITIQUE: 'Critical situation',
  ATTENTION: 'Needs monitoring',
  OK: 'Healthy situation',
  VIDE: 'No data',
};

@Component({
  selector: 'app-situation',
  templateUrl: './situation.component.html',
  styles: [
    `
      .statut { display: inline-flex; align-items: center; gap: 8px; }
      .statut i { width: 10px; height: 10px; border-radius: 50%; background: #9aa0a8; display: inline-block; }
      .statut.CRITIQUE i { background: #f87171; }
      .statut.ATTENTION i { background: #fbbf24; }
      .statut.OK i { background: #4ade80; }
      .head-actions { display: flex; align-items: center; gap: 12px; }
      .equation { display: grid; grid-template-columns: 1fr auto 1fr auto 1fr; gap: 16px; align-items: stretch; margin: 12px 0 4px; }
      .equation .op { display: flex; align-items: center; font-size: 28px; opacity: 0.4; }
      .bloc { padding: 20px; border: 1px solid rgba(255, 255, 255, 0.08); border-radius: 14px; }
      .bloc.total { background: rgba(255, 255, 255, 0.04); }
      .bloc strong { display: block; font-size: 30px; margin: 10px 0 6px; font-weight: 500; }
      .bloc p { margin: 0; opacity: 0.65; font-size: 13px; line-height: 1.5; }
      .etapes { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 12px; }
      .etapes li { padding: 14px 16px; border: 1px solid rgba(255, 255, 255, 0.08); border-radius: 12px; }
      .etapes li.fait { border-color: rgba(74, 222, 128, 0.35); }
      .etapes .num { font-family: ui-monospace, monospace; font-size: 11px; opacity: 0.5; letter-spacing: 0.08em; }
      .etapes b { display: block; margin: 6px 0 4px; }
      .etapes small { opacity: 0.65; }
      .etapes a { display: inline-block; margin-top: 8px; text-decoration: underline; font-size: 13px; }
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
      .niveau-CRITIQUE { color: #f87171; }
      .niveau-ATTENTION { color: #fbbf24; }
      .niveau-OK { color: #4ade80; }
      @media (max-width: 900px) { .equation { grid-template-columns: 1fr; } .equation .op { display: none; } }
      @media (max-width: 720px) { .alerte { grid-template-columns: 1fr; gap: 6px; } }
    `,
  ],
})
export class SituationComponent implements OnInit {
  private service = inject(ActuarialService);

  data: Situation | null = null;
  loading = false;
  error: string | null = null;

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.loading = true;
    this.error = null;
    this.service.situation().subscribe({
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

  strategyLabel(code: string | null | undefined): string {
    const labels: Record<string, string> = { CONSERVATRICE: 'Conservative', NEUTRE: 'Neutral', AGRESSIVE: 'Aggressive' };
    return code ? labels[code] ?? code : '';
  }

  niveauLabel(n: NiveauAlerte): string {
    return NIVEAUX[n] ?? n;
  }

  signe(n: number): string {
    return n > 0 ? '+' : '';
  }
}
