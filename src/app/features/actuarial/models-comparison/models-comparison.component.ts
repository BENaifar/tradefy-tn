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
        titre: 'Fréquence de sinistre',
        explication:
          'Le Gini mesure la capacité à classer les contrats du moins au plus risqué (plus haut = mieux). La déviance de Poisson mesure l\'écart avec la réalité (plus bas = mieux). Le modèle retenu est XGBoost Poisson.',
        rows: m.frequence,
      },
      {
        titre: 'Coût d\'un sinistre',
        explication:
          'Aucun modèle ne fait mieux qu\'un coût moyen constant : le coût d\'un sinistre se prédit très mal à partir du profil. La segmentation de la prime vient donc de la fréquence.',
        rows: m.cout,
      },
      {
        titre: 'Prime pure (fréquence × coût)',
        explication:
          'Total prédit / observé proche de 1 signifie que le niveau global de la prime est juste. Le modèle Tweedie direct sert de point de comparaison.',
        rows: m.prime,
      },
      {
        titre: 'Provisionnement',
        explication:
          'Comparaison des réserves par année entre Chain Ladder et Bornhuetter-Ferguson, avec l\'erreur type de Mack.',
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
