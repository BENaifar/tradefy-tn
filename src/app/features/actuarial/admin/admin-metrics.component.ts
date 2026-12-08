import { CommonModule } from '@angular/common';
import { Component, OnInit, inject } from '@angular/core';
import { AdminStats, MetricRow, ModelMetrics } from '../models/actuarial.models';
import { ActuarialService, messageErreur } from '../services/actuarial.service';

type Famille = keyof ModelMetrics;

@Component({
  selector: 'app-admin-metrics',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './admin-metrics.component.html',
  styleUrls: ['./admin-metrics.component.scss'],
})
export class AdminMetricsComponent implements OnInit {
  private service = inject(ActuarialService);

  readonly familles: { cle: Famille; label: string }[] = [
    { cle: 'frequence', label: 'Fréquence' },
    { cle: 'cout', label: 'Coût' },
    { cle: 'prime', label: 'Prime' },
    { cle: 'provisionnement', label: 'Provisionnement' },
  ];

  onglet: Famille = 'frequence';
  stats: AdminStats | null = null;
  metriques: ModelMetrics | null = null;
  errStats: string | null = null;
  errMetriques: string | null = null;

  ngOnInit(): void {
    this.service.adminStats().subscribe({
      next: (s) => (this.stats = s),
      error: (e) => (this.errStats = messageErreur(e)),
    });
    this.service.compareModels().subscribe({
      next: (m) => (this.metriques = m),
      error: (e) => (this.errMetriques = messageErreur(e)),
    });
  }

  get lignes(): MetricRow[] {
    return this.metriques?.[this.onglet] ?? [];
  }

  /** Colonnes = union des clés des lignes, dans l'ordre d'apparition. */
  get colonnes(): string[] {
    const cles: string[] = [];
    for (const l of this.lignes) {
      for (const k of Object.keys(l)) {
        if (!cles.includes(k)) cles.push(k);
      }
    }
    return cles;
  }

  libelle(cle: string): string {
    return cle.replace(/_/g, ' ');
  }

  valeur(v: string | number | null | undefined): string {
    if (v === null || v === undefined || v === '') return '—';
    if (typeof v === 'number') {
      return v.toLocaleString('fr-FR', { maximumFractionDigits: 4 });
    }
    return v;
  }

  nombre(n: number): string {
    return n.toLocaleString('fr-FR', { maximumFractionDigits: 0 });
  }

  entrees(o: Record<string, number> | undefined): { cle: string; n: number }[] {
    return Object.entries(o ?? {}).map(([cle, n]) => ({ cle, n }));
  }
}
