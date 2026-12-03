import { Component, Input, OnChanges, OnDestroy, SimpleChanges, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import { Profile, ShapExplanation } from '../models/actuarial.models';
import { ActuarialService, messageErreur } from '../services/actuarial.service';
import { brandLabel, regionLabel, zoneLabel } from '../shared/labels';

/** Libellés lisibles des variables du modèle (noms freMTPL2). */
const FEATURE_LABELS: Record<string, string> = {
  DrivAge: 'Âge du conducteur',
  BonusMalus: 'Bonus-malus',
  VehPower: 'Puissance du véhicule',
  VehAge: 'Âge du véhicule',
  Density: 'Densité de la commune',
  LogDensity: 'Densité de la commune',
  Area: 'Zone',
  VehGas: 'Carburant',
  Region: 'Région',
  VehBrand: 'Groupe de marque',
};

interface ShapRow {
  feature: string;
  label: string;
  valueLabel: string;
  shap: number;
  abs: number;
  up: boolean;
  width: number; // % de la demi-largeur de la piste
}

@Component({
  selector: 'app-shap-explanation',
  templateUrl: './shap-explanation.component.html',
  styles: [
    `
      .shap-rows { display: flex; flex-direction: column; gap: 14px; margin: 8px 0 20px; }
      .shap-row { display: grid; grid-template-columns: 220px 1fr 110px; align-items: center; gap: 16px; }
      .shap-label span { display: block; }
      .shap-label small { opacity: 0.55; font-size: 12px; }
      .shap-track { position: relative; height: 14px; border-radius: 7px; background: rgba(255, 255, 255, 0.05); }
      .shap-track::after { content: ''; position: absolute; left: 50%; top: -3px; bottom: -3px; width: 1px; background: rgba(255, 255, 255, 0.28); }
      .shap-bar { position: absolute; top: 0; bottom: 0; border-radius: 7px; transition: width 0.5s ease, left 0.5s ease; }
      .shap-bar.up { background: linear-gradient(90deg, #f87171, #ef4444); }
      .shap-bar.down { background: linear-gradient(90deg, #22c55e, #4ade80); }
      .shap-amount { text-align: right; font-variant-numeric: tabular-nums; }
      .shap-amount.up { color: #f87171; }
      .shap-amount.down { color: #4ade80; }
      .shap-note { border-top: 1px solid rgba(255, 255, 255, 0.08); padding-top: 14px; margin-top: 14px; }
      .shap-note p { margin: 6px 0 0; }
      .retry { margin-left: 12px; }
      @media (max-width: 760px) {
        .shap-row { grid-template-columns: 1fr; gap: 6px; }
        .shap-amount { text-align: left; }
      }
    `,
  ],
})
export class ShapExplanationComponent implements OnChanges, OnDestroy {
  private service = inject(ActuarialService);

  /** Profil exact qui a produit la simulation affichée. */
  @Input() profile: Profile | null = null;
  /** Change à chaque nouvelle simulation : relance le calcul SHAP. */
  @Input() simulationId: number | null = null;

  data: ShapExplanation | null = null;
  rows: ShapRow[] = [];
  gap = 0;
  ageShare = 0;
  loading = false;
  error: string | null = null;

  private sub?: Subscription;

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['simulationId'] || changes['profile']) {
      this.load();
    }
  }

  ngOnDestroy(): void {
    this.sub?.unsubscribe();
  }

  load(): void {
    this.sub?.unsubscribe();
    if (!this.profile) {
      return;
    }
    const profile = this.profile;
    this.loading = true;
    this.error = null;
    this.data = null;
    this.sub = this.service.explain(profile).subscribe({
      next: (d) => {
        this.data = d;
        this.build(d, profile);
        this.loading = false;
      },
      error: (e) => {
        this.error = messageErreur(e);
        this.loading = false;
      },
    });
  }

  get top(): ShapRow | null {
    return this.rows[0] ?? null;
  }

  private build(d: ShapExplanation, p: Profile): void {
    this.gap = d.prediction - d.base_value;
    const sorted = [...d.contributions].sort((a, b) => Math.abs(b.shap_eur) - Math.abs(a.shap_eur));
    const max = Math.max(...sorted.map((c) => Math.abs(c.shap_eur)), 1e-9);
    this.rows = sorted.map((c) => ({
      feature: c.feature,
      label: FEATURE_LABELS[c.feature] ?? c.feature,
      valueLabel: this.valueLabel(c.feature, p),
      shap: c.shap_eur,
      abs: Math.abs(c.shap_eur),
      up: c.shap_eur >= 0,
      width: (Math.abs(c.shap_eur) / max) * 48,
    }));
    const total = this.rows.reduce((s, r) => s + r.abs, 0);
    const age = this.rows.find((r) => r.feature === 'DrivAge');
    this.ageShare = total > 0 && age ? (age.abs / total) * 100 : 0;
  }

  private valueLabel(feature: string, p: Profile): string {
    switch (feature) {
      case 'Region': return regionLabel(p.region);
      case 'VehBrand': return brandLabel(p.vehBrand);
      case 'Area': return zoneLabel(p.area);
      case 'DrivAge': return `${p.drivAge} ans`;
      case 'VehAge': return `${p.vehAge} an(s)`;
      case 'VehPower': return `${p.vehPower}`;
      case 'BonusMalus': return `${p.bonusMalus}`;
      case 'Density':
      case 'LogDensity': return `${p.density} hab./km²`;
      case 'VehGas': return p.vehGas;
      default: return '';
    }
  }
}
