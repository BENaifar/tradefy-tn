import { Component, inject } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { ReserveMethod, ReserveResult, TriangleData } from '../models/actuarial.models';
import { ActuarialService, messageErreur } from '../services/actuarial.service';

interface ChartBar {
  x: number;
  y: number;
  w: number;
  h: number;
  label: string;
  cx: number;
  yTop: number | null;
  yBottom: number | null;
}

interface ChartTick {
  y: number;
  label: string;
}

interface Chart {
  w: number;
  h: number;
  left: number;
  bars: ChartBar[];
  ticks: ChartTick[];
}

@Component({
  selector: 'app-reserve',
  templateUrl: './reserve.component.html',
})
export class ReserveComponent {
  private fb = inject(FormBuilder);
  private service = inject(ActuarialService);

  form = this.fb.nonNullable.group({
    methode: ['mack' as ReserveMethod],
    niveauConfiance: [0.95],
    aPriori: [null as number | null],
    json: [''],
  });

  triangle: TriangleData | null = null;
  result: ReserveResult | null = null;
  chart: Chart | null = null;
  loading = false;
  error: string | null = null;
  savedId: number | null = null;

  get methode(): ReserveMethod {
    return this.form.controls.methode.value;
  }

  get colonnes(): number[] {
    return this.triangle ? this.triangle.annees.map((_, i) => i + 1) : [];
  }

  loadDemo(): void {
    this.error = null;
    this.service.triangleDemo().subscribe({
      next: (t) => this.setTriangle(t),
      error: (e) => (this.error = messageErreur(e)),
    });
  }

  useJson(): void {
    this.error = null;
    try {
      const data = JSON.parse(this.form.controls.json.value);
      const cumule = data.triangle_cumule ?? data.triangleCumule;
      if (!Array.isArray(data.annees) || !Array.isArray(cumule)) {
        throw new Error('format');
      }
      this.setTriangle({ annees: data.annees, triangle_cumule: cumule });
    } catch {
      this.error =
        'Invalid JSON. Expected format: {"annees": [2020, 2021], "triangle_cumule": [[100, 150], [110, null]]}';
    }
  }

  private setTriangle(t: TriangleData): void {
    this.triangle = t;
    this.result = null;
    this.chart = null;
    this.savedId = null;
  }

  run(): void {
    if (!this.triangle) {
      return;
    }
    const v = this.form.getRawValue();
    if (v.methode === 'bornhuetter_ferguson' && (v.aPriori === null || v.aPriori <= 0)) {
      this.error = 'The Bornhuetter-Ferguson method requires an a priori ultimate cost (a positive number).';
      return;
    }
    this.loading = true;
    this.error = null;
    this.service
      .simulateReserve({
        methode: v.methode,
        annees: this.triangle.annees,
        triangleCumule: this.triangle.triangle_cumule,
        coutUltimeAPriori: v.methode === 'bornhuetter_ferguson' ? v.aPriori : null,
        niveauConfiance: v.methode === 'mack' ? v.niveauConfiance : null,
      })
      .subscribe({
        next: (r) => {
          this.result = r.resultat;
          this.savedId = r.id;
          this.chart = this.buildChart(r.resultat);
          this.loading = false;
        },
        error: (e) => {
          this.error = messageErreur(e);
          this.loading = false;
        },
      });
  }

  /** Histogramme SVG des réserves par année, avec barres d'erreur ±1,96 × erreur type (méthode de Mack). */
  private buildChart(r: ReserveResult): Chart {
    const w = 720;
    const h = 300;
    const left = 70;
    const right = 14;
    const top = 16;
    const bottom = 36;

    const hauts = r.par_annee.map((a) => a.reserve + 1.96 * (a.erreur_type ?? 0));
    const max = Math.max(...hauts, 1);
    const echelle = (valeur: number): number => top + (h - top - bottom) * (1 - valeur / max);

    const n = r.par_annee.length;
    const pas = (w - left - right) / n;
    const largeur = pas * 0.6;

    const bars: ChartBar[] = r.par_annee.map((a, i) => {
      const x = left + pas * i + (pas - largeur) / 2;
      const y = echelle(a.reserve);
      const hasErr = a.erreur_type !== null && a.erreur_type > 0;
      return {
        x,
        y,
        w: largeur,
        h: Math.max(echelle(0) - y, 0),
        label: String(a.annee),
        cx: x + largeur / 2,
        yTop: hasErr ? echelle(a.reserve + 1.96 * (a.erreur_type as number)) : null,
        yBottom: hasErr ? echelle(Math.max(a.reserve - 1.96 * (a.erreur_type as number), 0)) : null,
      };
    });

    const ticks: ChartTick[] = [0, 0.25, 0.5, 0.75, 1].map((f) => ({
      y: echelle(max * f),
      label: new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 }).format((max * f) / 1e6) + ' M',
    }));
    return { w, h, left, bars, ticks };
  }
}
