import { Component, OnInit, inject } from '@angular/core';
import {
  PageResponse,
  PremiumSimulation,
  ReserveHistoryItem,
  Strategie,
} from '../models/actuarial.models';
import { ActuarialService, messageErreur } from '../services/actuarial.service';

@Component({
  selector: 'app-history',
  templateUrl: './history.component.html',
})
export class HistoryComponent implements OnInit {
  private service = inject(ActuarialService);

  readonly taille = 10;
  primes: PageResponse<PremiumSimulation> | null = null;
  reserves: PageResponse<ReserveHistoryItem> | null = null;
  error: string | null = null;

  private readonly strategies: Record<Strategie, string> = {
    CONSERVATRICE: 'Conservative',
    NEUTRE: 'Neutral',
    AGRESSIVE: 'Aggressive',
  };

  strategyLabel(code: Strategie | null | undefined): string {
    return code ? this.strategies[code] ?? code : this.strategies.NEUTRE;
  }

  ngOnInit(): void {
    this.chargerPrimes(0);
    this.chargerReserves(0);
  }

  chargerPrimes(page: number): void {
    this.service.premiumHistory(page, this.taille).subscribe({
      next: (p) => (this.primes = p),
      error: (e) => (this.error = messageErreur(e)),
    });
  }

  chargerReserves(page: number): void {
    this.service.reserveHistory(page, this.taille).subscribe({
      next: (p) => (this.reserves = p),
      error: (e) => (this.error = messageErreur(e)),
    });
  }
}
