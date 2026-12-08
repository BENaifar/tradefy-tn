import { Component, OnInit, inject } from '@angular/core';
import { MetricRow, ModelMetrics } from '../models/actuarial.models';
import { ActuarialService, messageErreur } from '../services/actuarial.service';

interface Section {
  titre: string;
  explication: string;
  rows: MetricRow[];
  colonnes: string[];
  giniKey: string | null;
  giniMax: number;
}

@Component({
  selector: 'app-models-comparison',
  templateUrl: './models-comparison.component.html',
})
export class ModelsComparisonComponent implements OnInit {
  private service = inject(ActuarialService);

  sections: Section[] = [];
  loading = true;
  error: string | null = null;

  ngOnInit(): void {
    this.service.compareModels().subscribe({
      next: (m) => {
        this.sections = this.buildSections(m);
        this.loading = false;
      },
      error: (e) => {
        this.error = messageErreur(e);
        this.loading = false;
      },
    });
  }

  private buildSections(m: ModelMetrics): Section[] {
    const defs: { titre: string; explication: string; rows: MetricRow[] }[] = [
      {
        titre: 'Claim frequency',
        explication:
          'The Gini measures the ability to rank policies from least to most risky (higher = better). The Poisson deviance measures the gap with reality (lower = better). The selected model is XGBoost Poisson.',
        rows: m.frequence,
      },
      {
        titre: 'Claim cost',
        explication:
          'No model does better than a constant average cost: the cost of a claim is very hard to predict from the profile. Premium segmentation therefore comes from frequency.',
        rows: m.cout,
      },
      {
        titre: 'Pure premium (frequency × cost)',
        explication:
          'A predicted / observed total close to 1 means the overall premium level is right. The direct Tweedie model serves as a benchmark.',
        rows: m.prime,
      },
      {
        titre: 'Reserving',
        explication:
          'Comparison of reserves by year between Chain Ladder and Bornhuetter-Ferguson, with the Mack standard error.',
        rows: m.provisionnement,
      },
    ];
    return defs
      .filter((d) => d.rows.length > 0)
      .map((d) => {
        const colonnes = Object.keys(d.rows[0]);
        const giniKey = colonnes.find((c) => c.toLowerCase().startsWith('gini')) ?? null;
        const valeurs = giniKey
          ? d.rows.map((r) => Number(r[giniKey])).filter((v) => !Number.isNaN(v))
          : [];
        return { ...d, colonnes, giniKey, giniMax: valeurs.length > 0 ? Math.max(...valeurs, 0.0001) : 1 };
      });
  }

  cell(valeur: string | number | null): string {
    if (valeur === null) {
      return '—';
    }
    if (typeof valeur === 'number') {
      const decimales = Math.abs(valeur) >= 1000 ? 0 : 4;
      return new Intl.NumberFormat('fr-FR', {
        minimumFractionDigits: 0,
        maximumFractionDigits: decimales,
      }).format(valeur);
    }
    return valeur;
  }

  ginipct(section: Section, row: MetricRow): number {
    if (!section.giniKey) {
      return 0;
    }
    const v = Number(row[section.giniKey]);
    return Number.isNaN(v) ? 0 : Math.max((v / section.giniMax) * 100, 0);
  }
}
