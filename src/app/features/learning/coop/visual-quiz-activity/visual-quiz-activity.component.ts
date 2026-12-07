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
      title: 'Visual Challenge — Order Book & Spread',
      question: 'Look at the EUR/USD order book below. What is the current spread (Bid-Ask gap), and what is the risk if you place a large market order?',
      asset: 'EUR/USD',
      currentPrice: 1.0880,
      situation: 'Reduced liquidity in the order book: gap between the best buyer and the best seller.',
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
        { key: 'A', label: 'Spread = 0.0006 (6 pips) — High slippage risk on a market order' },
        { key: 'B', label: 'Spread = 0.0001 (1 pip) — Plentiful liquidity with no slippage' },
        { key: 'C', label: 'Spread = 0.0025 (25 pips) — Market closed' },
        { key: 'D', label: 'No spread — Execution guaranteed at the average price' }
      ],
      correctKey: 'A',
      explanation: 'The best Ask (1.0884) minus the best Bid (1.0878) gives a spread of 0.0006 (6 pips). Since the first Ask level only offers 90 lots, a large market order would consume the following levels (slippage).'
    };
  }
}
