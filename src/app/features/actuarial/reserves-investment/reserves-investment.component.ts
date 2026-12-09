import { Component, OnInit, inject } from '@angular/core';
import { ReserveInvestment } from '../models/actuarial.models';
import { ActuarialService, messageErreur } from '../services/actuarial.service';

interface Ligne {
  ticker: string;
  poids: number;
}

/** Répartition proposée au départ (titres de la salle de marché, modifiable). */
const REPARTITION_DEFAUT: Ligne[] = [
  { ticker: 'SFBT', poids: 20 },
  { ticker: 'DELICE', poids: 15 },
  { ticker: 'PGH', poids: 15 },
  { ticker: 'BIAT', poids: 20 },
  { ticker: 'STAR', poids: 15 },
  { ticker: 'CC', poids: 15 },
];

@Component({
  selector: 'app-reserves-investment',
  templateUrl: './reserves-investment.component.html',
  styles: [
    `
      .grid-form { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 16px; margin: 8px 0 20px; }
      .grid-form label { display: flex; flex-direction: column; gap: 6px; font-size: 13px; }
      .lignes-form { display: flex; flex-direction: column; gap: 8px; margin-bottom: 12px; max-width: 520px; }
      .ligne-form { display: grid; grid-template-columns: 1fr 110px 36px; gap: 10px; align-items: center; }
      .somme { margin: 4px 0 16px; font-size: 13px; }
      .actions { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; }
    `,
  ],
})
export class ReservesInvestmentComponent implements OnInit {
  private service = inject(ActuarialService);

  lignes: Ligne[] = REPARTITION_DEFAUT.map((l) => ({ ...l }));
  partReservePct = 5;
  tauxChange = 3.35;

  data: ReserveInvestment | null = null;
  loading = false;
  saving = false;
  error: string | null = null;

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.loading = true;
    this.service.reserveInvestment().subscribe({
      next: (r) => {
        this.data = r.investissement;
        this.loading = false;
      },
      error: (e) => {
        this.error = messageErreur(e);
        this.loading = false;
      },
    });
  }

  get somme(): number {
    return Math.round(this.lignes.reduce((s, l) => s + (Number(l.poids) || 0), 0) * 100) / 100;
  }

  get formulaireValide(): boolean {
    return (
      this.lignes.length > 0 &&
      this.lignes.every((l) => l.ticker.trim().length > 0 && Number(l.poids) > 0) &&
      Math.abs(this.somme - 100) < 0.01 &&
      this.partReservePct >= 1 &&
      this.partReservePct <= 100 &&
      this.tauxChange > 0
    );
  }

  ajouterLigne(): void {
    if (this.lignes.length < 10) {
      this.lignes.push({ ticker: '', poids: 0 });
    }
  }

  retirerLigne(i: number): void {
    this.lignes.splice(i, 1);
  }

  repartitionEgale(): void {
    const n = this.lignes.length;
    if (n === 0) return;
    const base = Math.floor((100 / n) * 100) / 100;
    this.lignes.forEach((l) => (l.poids = base));
    this.lignes[n - 1].poids = Math.round((100 - base * (n - 1)) * 100) / 100;
  }

  investir(): void {
    if (!this.formulaireValide) return;
    this.saving = true;
    this.error = null;
    this.service
      .investReserves({
        partReservePct: this.partReservePct,
        tauxChange: this.tauxChange,
        lignes: this.lignes.map((l) => ({ ticker: l.ticker.trim().toUpperCase(), poids: Number(l.poids) })),
      })
      .subscribe({
        next: (r) => {
          this.data = r;
          this.saving = false;
        },
        error: (e) => {
          this.error = messageErreur(e);
          this.saving = false;
        },
      });
  }
}
