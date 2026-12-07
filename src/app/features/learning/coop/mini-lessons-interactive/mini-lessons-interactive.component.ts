import { Component, EventEmitter, Input, OnChanges, OnDestroy, OnInit, Output, SimpleChanges } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { VoiceCopilotService } from '../../../../core/services/voice-copilot.service';

export type MiniLessonTopic = 'STOP_LOSS' | 'CANDLES' | 'ORDER_BOOK';

@Component({
  selector: 'app-mini-lessons-interactive',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './mini-lessons-interactive.component.html',
  styleUrls: ['./mini-lessons-interactive.component.scss']
})
export class MiniLessonsInteractiveComponent implements OnInit, OnChanges, OnDestroy {
  @Input() initialTopic: MiniLessonTopic = 'STOP_LOSS';
  @Output() closed = new EventEmitter<void>();

  activeTopic: MiniLessonTopic = 'STOP_LOSS';
  isSpeaking = false;

  // ===== MINI-LEÇON A : STOP-LOSS (MODÈLE PÉDAGOGIQUE 100 €) =====
  readonly slEntryEur = 100;
  slStopEur = 92; // manipulable de 80 € à 99 €
  slShowHint = false;
  slShowTheory = false;
  slChallengeGuess: number | null = null;
  slChallengeCorrect: boolean | null = null;

  // ===== MINI-LEÇON B : BOUGIES JAPONAISES (CLIC SUR PARTIES + 2 DÉFIS) =====
  candleStage = 4; // 1: Open, 2: High/Low, 3: Body, 4: Close
  candleAnimating = false;
  candleType: 'BULLISH' | 'BEARISH' = 'BULLISH';
  selectedCandlePart: 'UPPER_WICK' | 'BODY' | 'LOWER_WICK' | 'OPEN' | 'CLOSE' | null = null;
  candleCloseGuess: string | null = null;
  candleCloseCorrect: boolean | null = null;
  candleDirectionGuess: string | null = null;
  candleDirectionCorrect: boolean | null = null;
  private candleAnimTimer: any = null;

  // ===== MINI-LEÇON C : CARNET D'ORDRES (LIQUIDITÉ ANIMÉE + DÉFI SPREAD) =====
  hypotheticalOrderLots = 150;
  obAnimating = false;
  private obAnimTimer: any = null;
  selectedObLevelInfo = '';
  readonly obAsks = [
    { price: 100.2, volume: 90 },
    { price: 100.5, volume: 220 },
    { price: 101.0, volume: 450 }
  ];
  readonly obBids = [
    { price: 99.8, volume: 120 },
    { price: 99.5, volume: 300 },
    { price: 99.0, volume: 600 }
  ];
  obSpreadChallengeGuess: string | null = null;
  obSpreadChallengeCorrect: boolean | null = null;

  readonly spreadCases = [
    { key: 'A', label: 'Best Bid = €99.90 • Best Ask = €100.10', spread: '€0.20' },
    { key: 'B', label: 'Best Bid = €99.50 • Best Ask = €100.00', spread: '€0.50' },
    { key: 'C', label: 'Best Bid = €99.00 • Best Ask = €100.00', spread: '€1.00' },
    { key: 'D', label: 'Best Bid = €99.95 • Best Ask = €100.00', spread: '€0.05' }
  ];

  constructor(private voiceCopilot: VoiceCopilotService) {}

  ngOnInit(): void {
    this.activeTopic = this.initialTopic || 'STOP_LOSS';
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['initialTopic'] && this.initialTopic) {
      this.selectTopic(this.initialTopic);
    }
  }

  selectTopic(topic: MiniLessonTopic): void {
    this.stopAllAnimationsAndVoice();
    this.activeTopic = topic;
  }

  // ==================== COACH VOCAL DISCRET ====================
  toggleSpeakExplanation(text: string): void {
    if (this.isSpeaking) {
      this.voiceCopilot.stopSpeaking();
      this.isSpeaking = false;
      return;
    }
    this.voiceCopilot.stopSpeaking();
    this.isSpeaking = true;
    this.voiceCopilot.speak(text, () => {
      this.isSpeaking = false;
    });
  }

  // ==================== STOP-LOSS (100 €) ====================
  get slTheoreticalLossEur(): number {
    return Number((this.slEntryEur - this.slStopEur).toFixed(2));
  }

  get slDistancePercent(): number {
    return Number((((this.slEntryEur - this.slStopEur) / this.slEntryEur) * 100).toFixed(1));
  }

  get slCoachExplanation(): string {
    const loss = this.slTheoreticalLossEur;
    if (loss <= 2) {
      return `Your Stop-Loss is very close (€${this.slStopEur}). The theoretical loss is small (€${loss}), but ordinary market noise could trigger the exit.`;
    }
    if (loss <= 6) {
      return `At €${this.slStopEur}, your theoretical loss for one unit (excluding fees and assuming execution at €${this.slStopEur}) is €${loss}. When you move the Stop-Loss further from the entry price, the potential loss increases if the position size stays the same.`;
    }
    return `Careful: at €${this.slStopEur}, your potential loss reaches €${loss} (${this.slDistancePercent}%). Always think about the maximum acceptable risk before entering.`;
  }

  get slEntryY(): number {
    return 28; // 100 € en haut du schéma
  }

  get slStopY(): number {
    // Map [80 .. 99] -> Y [95 .. 32]
    const clamped = Math.min(99, Math.max(80, this.slStopEur));
    return 32 + ((99 - clamped) / 19) * 62;
  }

  answerStopLossChallenge(price: number): void {
    this.slChallengeGuess = price;
    this.slChallengeCorrect = price === 95;
  }

  retryStopLossChallenge(): void {
    this.slChallengeGuess = null;
    this.slChallengeCorrect = null;
  }

  // ==================== BOUGIES JAPONAISES ====================
  playCandleFormation(): void {
    this.stopCandleAnim();
    this.candleStage = 1;
    this.candleAnimating = true;
    this.candleAnimTimer = setInterval(() => {
      if (this.candleStage < 4) {
        this.candleStage++;
      } else {
        this.stopCandleAnim();
      }
    }, 700);
  }

  pauseCandleFormation(): void {
    this.stopCandleAnim();
  }

  inspectCandlePart(part: 'UPPER_WICK' | 'BODY' | 'LOWER_WICK' | 'OPEN' | 'CLOSE'): void {
    this.selectedCandlePart = part;
  }

  get candlePartExplanation(): string {
    switch (this.selectedCandlePart) {
      case 'UPPER_WICK':
        return 'This upper wick shows the highest price reached during the period before a pullback.';
      case 'LOWER_WICK':
        return 'This lower wick shows the lowest price reached during the period before a rebound.';
      case 'BODY':
        return 'The body represents the gap between the opening price and the closing price of the period.';
      case 'OPEN':
        return 'The opening level marks the first price traded at the start of the period.';
      case 'CLOSE':
        return this.candleType === 'BULLISH'
          ? 'The close is above the open: buyers ended the period in a position of strength (regardless of the configured colour).'
          : 'The close is below the open: sellers dominated the period (regardless of the configured colour).';
      default:
        return 'Click on a part of the candle (wick, body, open or close) to discover its role.';
    }
  }

  answerCandleClose(choice: string): void {
    this.candleCloseGuess = choice;
    this.candleCloseCorrect =
      (this.candleType === 'BULLISH' && choice === 'TOP_BODY') ||
      (this.candleType === 'BEARISH' && choice === 'BOTTOM_BODY');
  }

  answerCandleDirection(choice: string): void {
    this.candleDirectionGuess = choice;
    this.candleDirectionCorrect = choice === this.candleType;
  }

  // ==================== CARNET D'ORDRES ====================
  get obSpreadEur(): number {
    return Number((this.obAsks[0].price - this.obBids[0].price).toFixed(2));
  }

  inspectOrderBookSide(side: 'BID' | 'ASK', price: number, vol: number): void {
    if (side === 'ASK') {
      this.selectedObLevelInfo = `Sell price (Ask) at €${price.toFixed(2)}: ${vol} units available. ${price === this.obAsks[0].price ? 'This is the best sell price available to an immediate buyer.' : 'This level is only executed once the level below is fully consumed.'}`;
    } else {
      this.selectedObLevelInfo = `Buy price (Bid) at €${price.toFixed(2)}: ${vol} units wanted. ${price === this.obBids[0].price ? 'This is the best buy price available.' : 'A pending buy level lower down the order book.'}`;
    }
  }

  toggleLiquidityDemo(): void {
    if (this.obAnimating) {
      this.stopObAnim();
      return;
    }
    this.hypotheticalOrderLots = 30;
    this.obAnimating = true;
    this.obAnimTimer = setInterval(() => {
      if (this.hypotheticalOrderLots < 390) {
        this.hypotheticalOrderLots += 60;
      } else {
        this.stopObAnim();
      }
    }, 650);
  }

  getAskConsumption(askVolume: number, index: number): number {
    let remaining = this.hypotheticalOrderLots;
    for (let i = 0; i < index; i++) {
      remaining = Math.max(0, remaining - this.obAsks[i].volume);
    }
    return Math.min(askVolume, remaining);
  }

  get obEstimatedAvgPrice(): number {
    let remaining = this.hypotheticalOrderLots;
    let totalCost = 0;
    let filled = 0;
    for (const level of this.obAsks) {
      if (remaining <= 0) break;
      const take = Math.min(remaining, level.volume);
      totalCost += take * level.price;
      filled += take;
      remaining -= take;
    }
    return filled > 0 ? Number((totalCost / filled).toFixed(3)) : this.obAsks[0].price;
  }

  answerSpreadChallenge(key: string): void {
    this.obSpreadChallengeGuess = key;
    // Quel carnet présente un spread exactement égal à 0.50 € ? -> B (100.00 - 99.50 = 0.50)
    this.obSpreadChallengeCorrect = key === 'B';
  }

  private stopCandleAnim(): void {
    this.candleAnimating = false;
    if (this.candleAnimTimer) {
      clearInterval(this.candleAnimTimer);
      this.candleAnimTimer = null;
    }
  }

  private stopObAnim(): void {
    this.obAnimating = false;
    if (this.obAnimTimer) {
      clearInterval(this.obAnimTimer);
      this.obAnimTimer = null;
    }
  }

  private stopAllAnimationsAndVoice(): void {
    this.stopCandleAnim();
    this.stopObAnim();
    this.voiceCopilot.stopSpeaking();
    this.isSpeaking = false;
  }

  ngOnDestroy(): void {
    this.stopAllAnimationsAndVoice();
  }
}
