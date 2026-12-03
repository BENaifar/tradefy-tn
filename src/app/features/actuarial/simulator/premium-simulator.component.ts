import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, Validators } from '@angular/forms';
import { Metadata, PremiumSimulation, Product, Profile, Strategie } from '../models/actuarial.models';
import { ActuarialService, messageErreur } from '../services/actuarial.service';
import { brandLabel, regionLabel, zoneFromDensity, zoneLabel } from '../shared/labels';

interface BarItem {
  label: string;
  value: number;
  pct: number;
  css: string;
}

interface StrategyRow {
  code: Strategie;
  label: string;
  chargement: number;
  primeCommerciale: number;
  marge: number;
  active: boolean;
}

/** Doit rester identique à StrategieTarifaire.java (ajustement en points de chargement). */
const STRATEGIES: { code: Strategie; label: string; ajustement: number; description: string }[] = [
  { code: 'CONSERVATRICE', label: 'Conservatrice', ajustement: 0.1, description: 'Prime plus élevée (+10 points de chargement) : marge de sécurité, moins de clients attendus.' },
  { code: 'NEUTRE', label: 'Neutre', ajustement: 0, description: 'Chargement du produit tel quel : tarif technique.' },
  { code: 'AGRESSIVE', label: 'Agressive', ajustement: -0.1, description: 'Prime plus basse (−10 points de chargement) : gagner des parts de marché, marge réduite.' },
];

@Component({
  selector: 'app-premium-simulator',
  templateUrl: './premium-simulator.component.html',
})
export class PremiumSimulatorComponent implements OnInit {
  private fb = inject(FormBuilder);
  private service = inject(ActuarialService);
  private destroyRef = inject(DestroyRef);

  form = this.fb.nonNullable.group({
    vehPower: [9, [Validators.required, Validators.min(0)]],
    vehAge: [2, [Validators.required, Validators.min(0)]],
    drivAge: [25, [Validators.required, Validators.min(18), Validators.max(120)]],
    bonusMalus: [100, [Validators.required, Validators.min(50)]],
    density: [3000, [Validators.required, Validators.min(1)]],
    area: ['D', Validators.required],
    vehBrand: ['B12', Validators.required],
    vehGas: ['Regular', Validators.required],
    region: ['R24', Validators.required],
    productId: [null as number | null],
    strategie: ['NEUTRE' as Strategie, Validators.required],
  });

  readonly strategies = STRATEGIES;
  readonly zoneLabel = zoneLabel;
  readonly regionLabel = regionLabel;
  readonly brandLabel = brandLabel;

  meta: Metadata | null = null;
  products: Product[] = [];
  result: PremiumSimulation | null = null;
  /** Profil exact de la dernière simulation (sert à l'explication SHAP). */
  lastProfile: Profile | null = null;
  bars: BarItem[] = [];
  strategyRows: StrategyRow[] = [];
  loading = false;
  error: string | null = null;

  ngOnInit(): void {
    // La zone se déduit de la densité : on la recalcule à chaque modification de la densité.
    this.updateZone();
    this.form.controls.density.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.updateZone());

    this.service.metadata().subscribe({
      next: (m) => {
        this.meta = m;
        this.ensureIn('vehBrand', m.VehBrand);
        this.ensureIn('vehGas', m.VehGas);
        this.ensureIn('region', m.Region);
      },
      error: (e) => (this.error = messageErreur(e)),
    });
    this.service.products().subscribe({
      next: (p) => (this.products = p),
      error: (e) => (this.error = messageErreur(e)),
    });
  }

  private updateZone(): void {
    const d = this.form.controls.density.value;
    if (typeof d === 'number' && !Number.isNaN(d) && d >= 1) {
      this.form.controls.area.setValue(zoneFromDensity(d), { emitEvent: false });
    }
  }

  /** Si la valeur par défaut n'existe pas dans la liste du modèle, on prend la première valeur acceptée. */
  private ensureIn(control: 'area' | 'vehBrand' | 'vehGas' | 'region', valeurs: string[]): void {
    const courant = this.form.controls[control];
    if (valeurs.length > 0 && !valeurs.includes(courant.value)) {
      courant.setValue(valeurs[0]);
    }
  }

  /** Description de la stratégie sélectionnée dans le formulaire. */
  get strategyHint(): string {
    return STRATEGIES.find((s) => s.code === this.form.controls.strategie.value)?.description ?? '';
  }

  strategyLabel(code: Strategie): string {
    return STRATEGIES.find((s) => s.code === code)?.label ?? code;
  }

  /** Traduit le coefficient bonus-malus saisi en phrase claire. */
  get bonusMalusHint(): string {
    const v = this.form.controls.bonusMalus.value;
    if (v === null || Number.isNaN(v)) {
      return '';
    }
    if (v < 100) {
      return `Bonus de ${100 - v} % : bon historique, sans accident responsable récent.`;
    }
    if (v === 100) {
      return 'Coefficient neutre : première assurance, ou historique sans bonus ni malus.';
    }
    return `Malus de ${v - 100} % : accident(s) responsable(s) récent(s).`;
  }

  /** Décrit en mots la densité de population saisie. */
  get densityHint(): string {
    const d = this.form.controls.density.value;
    if (d === null || Number.isNaN(d) || d < 1) {
      return '';
    }
    if (d < 50) {
      return 'Très peu dense : campagne ou village isolé.';
    }
    if (d < 500) {
      return 'Peu dense : village ou petite commune.';
    }
    if (d < 2000) {
      return 'Densité moyenne : petite ville.';
    }
    if (d < 6000) {
      return 'Dense : grande ville.';
    }
    return "Très dense : centre d'une grande agglomération.";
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
    const profile: Profile = {
      vehPower: v.vehPower,
      vehAge: v.vehAge,
      drivAge: v.drivAge,
      bonusMalus: v.bonusMalus,
      density: v.density,
      area: v.area,
      vehBrand: v.vehBrand,
      vehGas: v.vehGas,
      region: v.region,
    };
    this.lastProfile = profile;
    this.loading = true;
    this.error = null;
    this.service.simulatePremium({ profile, productId: v.productId, strategie: v.strategie }).subscribe({
      next: (r) => {
        this.result = r;
        this.bars = this.buildBars(r);
        this.strategyRows = this.buildStrategies(r);
        this.loading = false;
      },
      error: (e) => {
        this.error = messageErreur(e);
        this.loading = false;
      },
    });
  }

  /** Compare les trois stratégies sur le même profil (même prime pure, chargements différents). */
  private buildStrategies(r: PremiumSimulation): StrategyRow[] {
    const courante = STRATEGIES.find((s) => s.code === r.strategie) ?? STRATEGIES[1];
    const chargementProduit = r.chargement - courante.ajustement;
    return STRATEGIES.map((s) => {
      const chargement = Math.max(0, chargementProduit + s.ajustement);
      const active = s.code === (r.strategie ?? 'NEUTRE');
      // Stratégie choisie : on reprend la valeur exacte du serveur (évite un écart d'un centime d'arrondi).
      const primeCommerciale = active ? r.primeCommerciale : r.primePure * (1 + chargement);
      return {
        code: s.code,
        label: s.label,
        chargement: active ? r.chargement : chargement,
        primeCommerciale,
        marge: primeCommerciale - r.primePure,
        active,
      };
    });
  }

  private buildBars(r: PremiumSimulation): BarItem[] {
    const items = [
      { label: 'Prime pure (sinistres attendus)', value: r.primePure, css: 'soft' },
      { label: 'Prime commerciale technique', value: r.primeCommerciale, css: '' },
      { label: 'Tarif de référence (grille simple)', value: r.tarifReference, css: 'alt' },
    ];
    const max = Math.max(...items.map((i) => i.value), 1);
    return items.map((i) => ({ ...i, pct: (i.value / max) * 100 }));
  }
}
