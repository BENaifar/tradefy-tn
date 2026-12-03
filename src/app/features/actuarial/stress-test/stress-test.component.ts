import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { StressResponse, StressResult, StressScenarioInput } from '../models/actuarial.models';
import { ActuarialService, messageErreur } from '../services/actuarial.service';

/** Scénarios prêts à démontrer. */
const PRESETS: StressScenarioInput[] = [
  { nom: 'Sinistralité seule', chocFrequencePct: 30, chocCoutPct: 20, chocActionsPct: 0 },
  { nom: 'Marché seul (krach actions)', chocFrequencePct: 0, chocCoutPct: 0, chocActionsPct: -30 },
  { nom: 'Combiné', chocFrequencePct: 30, chocCoutPct: 20, chocActionsPct: -30 },
  { nom: 'Extrême', chocFrequencePct: 50, chocCoutPct: 30, chocActionsPct: -40 },
];

@Component({
  selector: 'app-stress-test',
  templateUrl: './stress-test.component.html',
  styles: [
    `
      .grid-form { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 16px; margin: 8px 0 16px; }
      .grid-form label { display: flex; flex-direction: column; gap: 6px; font-size: 13px; }
      .actions { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; }
      .liens { display: flex; gap: 12px; flex-wrap: wrap; margin-top: 12px; }
      .liens a { text-decoration: underline; }
      tr.base td { opacity: 0.7; }
      .niveau-CRITIQUE { color: #f87171; }
      .niveau-ATTENTION { color: #fbbf24; }
      .niveau-OK { color: #4ade80; }
    `,
  ],
})
export class StressTestComponent implements OnInit, OnDestroy {
  private service = inject(ActuarialService);

  perso: StressScenarioInput = { nom: 'Personnalisé', chocFrequencePct: 20, chocCoutPct: 10, chocActionsPct: -20 };

  data: StressResponse | null = null;
  loading = false;
  error: string | null = null;

  private minuteur: ReturnType<typeof setTimeout> | null = null;

  ngOnInit(): void {
    this.lancer();
  }

  ngOnDestroy(): void {
    if (this.minuteur) clearTimeout(this.minuteur);
  }

  /** Recalcule automatiquement 0,4 s après la dernière frappe. */
  maj(champ: 'chocFrequencePct' | 'chocCoutPct' | 'chocActionsPct', valeur: number | null): void {
    this.perso[champ] = valeur ?? 0;
    if (this.minuteur) clearTimeout(this.minuteur);
    this.minuteur = setTimeout(() => this.lancer(), 400);
  }

  /** Résultat du scénario personnalisé (dernier de la liste). */
  get resultatPerso(): StressResult | null {
    const r = this.data?.resultats ?? [];
    return r.length ? r[r.length - 1] : null;
  }

  get persoValide(): boolean {
    const p = this.perso;
    return (
      p.chocFrequencePct >= -50 && p.chocFrequencePct <= 300 &&
      p.chocCoutPct >= -50 && p.chocCoutPct <= 300 &&
      p.chocActionsPct >= -90 && p.chocActionsPct <= 50
    );
  }

  lancer(): void {
    if (!this.persoValide) return;
    this.loading = true;
    this.error = null;
    this.service.stress([...PRESETS, { ...this.perso }]).subscribe({
      next: (d) => {
        this.data = d;
        this.loading = false;
      },
      error: (e) => {
        this.data = null;
        this.error = messageErreur(e);
        this.loading = false;
      },
    });
  }

  /** Base en première ligne, puis les scénarios. */
  get lignes(): StressResult[] {
    return this.data ? [this.data.base, ...this.data.resultats] : [];
  }

  get pire(): StressResult | null {
    const r = this.data?.resultats.filter((x) => x.global) ?? [];
    return r.length ? r.reduce((a, b) => (a.global!.resultatEur <= b.global!.resultatEur ? a : b)) : null;
  }

  signe(n: number): string {
    return n > 0 ? '+' : '';
  }
}
