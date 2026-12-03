import { Component, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { PortfolioSegment, PortfolioSimulation, Strategie, Tarification } from '../models/actuarial.models';
import { ActuarialService, messageErreur } from '../services/actuarial.service';
import { zoneLabel } from '../shared/labels';

type VueSegment = 'age' | 'zone' | 'bonus_malus';

@Component({
  selector: 'app-insurance-portfolio',
  templateUrl: './insurance-portfolio.component.html',
  styles: [
    `
      .vues { display: flex; gap: 8px; flex-wrap: wrap; margin: 4px 0 16px; }
      .act-btn.active { outline: 1px solid rgba(255, 255, 255, 0.5); }
      .lr-cell { display: grid; grid-template-columns: 1fr 64px; align-items: center; gap: 10px; min-width: 170px; }
      .lr-track { height: 8px; border-radius: 4px; background: rgba(255, 255, 255, 0.06); overflow: hidden; }
      .lr-fill { height: 100%; border-radius: 4px; background: #4ade80; }
      .lr-fill.warn { background: #fbbf24; }
      .lr-fill.bad { background: #f87171; }
      .split { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; }
      .split > div { min-width: 0; } /* sans cela, un tableau large élargit la colonne et déborde du cadre */
      @media (max-width: 1100px) { .split { grid-template-columns: 1fr; } }
    `,
  ],
})
export class InsurancePortfolioComponent {
  private fb = inject(FormBuilder);
  private service = inject(ActuarialService);

  readonly strategies: { code: Strategie; label: string }[] = [
    { code: 'CONSERVATRICE', label: 'Conservatrice' },
    { code: 'NEUTRE', label: 'Neutre' },
    { code: 'AGRESSIVE', label: 'Agressive' },
  ];
  readonly vues: { code: VueSegment; label: string }[] = [
    { code: 'age', label: "Tranche d'âge" },
    { code: 'zone', label: 'Zone (densité)' },
    { code: 'bonus_malus', label: 'Bonus-malus' },
  ];
  readonly zoneLabel = zoneLabel;

  form = this.fb.nonNullable.group({
    nbContrats: [2000, [Validators.required, Validators.min(1000), Validators.max(5000)]],
    strategie: ['NEUTRE' as Strategie, Validators.required],
    tarification: ['GRILLE' as Tarification, Validators.required],
    ratioFraisPct: [15, [Validators.required, Validators.min(0), Validators.max(90)]],
  });

  result: PortfolioSimulation | null = null;
  /** Stratégie de la simulation affichée (pas celle du formulaire, modifiable après coup). */
  strategieUtilisee: Strategie = 'NEUTRE';
  vue: VueSegment = 'age';
  loading = false;
  error: string | null = null;

  get segments(): PortfolioSegment[] {
    return this.result?.resultat.segments[this.vue] ?? [];
  }

  /** Marge technique gagnée (ou perdue) en facturant le prix du modèle plutôt que la grille. */
  get gainMarge(): number {
    const c = this.result?.resultat.comparaison;
    return c ? c.modele.marge_technique - c.grille.marge_technique : 0;
  }

  /** Baisse du combined ratio en points (positive = amélioration). */
  get gainCombinedPoints(): number {
    const c = this.result?.resultat.comparaison;
    return c ? (c.grille.combined_ratio - c.modele.combined_ratio) * 100 : 0;
  }

  get ecartPrimes(): number {
    const c = this.result?.resultat.comparaison;
    return c ? c.modele.primes_facturees - c.grille.primes_facturees : 0;
  }

  isInvalid(name: string): boolean {
    const c = this.form.get(name);
    return !!c && c.invalid && (c.touched || c.dirty);
  }

  simulate(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.loading = true;
    this.error = null;
    this.service
      .simulatePortfolio({
        nbContrats: v.nbContrats,
        strategie: v.strategie,
        ratioFrais: v.ratioFraisPct / 100,
        tarification: v.tarification,
      })
      .subscribe({
        next: (r) => {
          this.result = r;
          this.strategieUtilisee = v.strategie;
          this.loading = false;
        },
        error: (e) => {
          this.error = messageErreur(e);
          this.loading = false;
        },
      });
  }

  strategyLabel(code: Strategie): string {
    return this.strategies.find((s) => s.code === code)?.label ?? code;
  }

  /** Largeur de la barre de loss ratio : 100 % de la piste = loss ratio de 120 %. */
  lrWidth(lr: number): number {
    return Math.min(100, (lr / 1.2) * 100);
  }

  lrClass(lr: number): string {
    return lr > 1 ? 'bad' : lr > 0.85 ? 'warn' : '';
  }
}
