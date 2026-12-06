import { Component, EventEmitter, Input, OnInit, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TradingChartComponent } from '../../../../shared/components/trading-chart/trading-chart.component';

export type VisualActivityType = 'CANDLE' | 'STOP_LOSS' | 'ORDER_BOOK' | 'ORDER_STEPS' | 'MINI_SCENARIO';

export interface VisualActivityPrompt {
  id: string;
  type: VisualActivityType;
  title: string;
  question: string;
  asset: string;
  currentPrice: number;
  situation: string;
  options: { key: string; label: string; detail?: string }[];
  correctKey: string;
  explanation: string;
  orderBook?: {
    bids: { price: number; volume: number }[];
    asks: { price: number; volume: number }[];
  };
  stepsToOrder?: string[];
}

@Component({
  selector: 'app-visual-quiz-activity',
  standalone: true,
  imports: [CommonModule, TradingChartComponent],
  templateUrl: './visual-quiz-activity.component.html',
  styleUrls: ['./visual-quiz-activity.component.scss']
})
export class VisualQuizActivityComponent implements OnInit {
  @Input() activity?: VisualActivityPrompt;
  @Input() mode: 'COOP_STEP' | 'PRACTICE' = 'PRACTICE';
  @Output() completed = new EventEmitter<{ activityId: string; correct: boolean; selectedKey: string }>();

  selectedKey: string | null = null;
  submitted = false;
  isCorrect = false;

  // Type D : réordonnancement
  orderedSteps: string[] = [];

  ngOnInit(): void {
    if (!this.activity) {
      this.activity = this.getDefaultMicrostructureActivity();
    }
    if (this.activity.type === 'ORDER_STEPS' && this.activity.stepsToOrder) {
      this.orderedSteps = [...this.activity.stepsToOrder];
    }
  }

  selectOption(key: string): void {
    if (this.submitted) return;
    this.selectedKey = key;
  }

  moveStep(index: number, direction: -1 | 1): void {
    if (this.submitted) return;
    const target = index + direction;
    if (target < 0 || target >= this.orderedSteps.length) return;
    const copy = [...this.orderedSteps];
    const [item] = copy.splice(index, 1);
    copy.splice(target, 0, item);
    this.orderedSteps = copy;
    // Encodage déterministe vers A/B/C/D si applicable
    const joined = this.orderedSteps.join(' -> ');
    const matched = this.activity?.options.find((o) => o.label === joined);
    this.selectedKey = matched ? matched.key : 'CUSTOM';
  }

  submitAnswer(): void {
    if (!this.activity || !this.selectedKey || this.submitted) return;
    this.submitted = true;
    this.isCorrect = this.selectedKey === this.activity.correctKey;
    this.completed.emit({
      activityId: this.activity.id,
      correct: this.isCorrect,
      selectedKey: this.selectedKey
    });
  }

  resetActivity(): void {
    this.selectedKey = null;
    this.submitted = false;
    this.isCorrect = false;
    if (this.activity?.type === 'ORDER_STEPS' && this.activity.stepsToOrder) {
      this.orderedSteps = [...this.activity.stepsToOrder];
    }
  }

  private getDefaultMicrostructureActivity(): VisualActivityPrompt {
    return {
      id: 'MICRO_OB_01',
      type: 'ORDER_BOOK',
      title: 'Défi Visuel — Carnet d\'ordres & Spread',
      question: 'Observez le carnet d\'ordres EUR/USD ci-dessous. Quel est le spread (écart Bid-Ask) actuel et quel est le risque si vous passez un gros ordre au marché ?',
      asset: 'EUR/USD',
      currentPrice: 1.0880,
      situation: 'Liquidité réduite sur le carnet : écart entre meilleur acheteur et meilleur vendeur.',
      orderBook: {
        bids: [
          { price: 1.0878, volume: 120 },
          { price: 1.0875, volume: 350 },
          { price: 1.0870, volume: 800 }
        ],
        asks: [
          { price: 1.0884, volume: 90 },
          { price: 1.0889, volume: 220 },
          { price: 1.0895, volume: 650 }
        ]
      },
      options: [
        { key: 'A', label: 'Spread = 0.0006 (6 pips) — Risque de slippage élevé sur ordre au marché' },
        { key: 'B', label: 'Spread = 0.0001 (1 pip) — Liquidité abondante sans glissement' },
        { key: 'C', label: 'Spread = 0.0025 (25 pips) — Marché fermé' },
        { key: 'D', label: 'Aucun spread — Exécution garantie au prix moyen' }
      ],
      correctKey: 'A',
      explanation: 'Le meilleur Ask (1.0884) moins le meilleur Bid (1.0878) donne un spread de 0.0006 (6 pips). Comme le premier niveau Ask n\'offre que 90 lots, un gros ordre au marché consommerait les niveaux suivants (slippage).'
    };
  }
}
