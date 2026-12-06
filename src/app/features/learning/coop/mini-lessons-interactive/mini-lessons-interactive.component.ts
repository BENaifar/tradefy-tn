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
    { key: 'A', label: 'Meilleur Bid = 99.90 € • Meilleur Ask = 100.10 €', spread: '0.20 €' },
    { key: 'B', label: 'Meilleur Bid = 99.50 € • Meilleur Ask = 100.00 €', spread: '0.50 €' },
    { key: 'C', label: 'Meilleur Bid = 99.00 € • Meilleur Ask = 100.00 €', spread: '1.00 €' },
    { key: 'D', label: 'Meilleur Bid = 99.95 € • Meilleur Ask = 100.00 €', spread: '0.05 €' }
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
      return `Votre Stop-Loss est très proche (${this.slStopEur} €). La perte théorique est faible (${loss} €), mais un simple bruit de marché peut déclencher la sortie.`;
    }
    if (loss <= 6) {
      return `À ${this.slStopEur} €, votre perte théorique pour une unité (hors frais et en supposant une exécution à ${this.slStopEur} €) est de ${loss} €. Lorsque vous éloignez le Stop-Loss du prix d'entrée, la perte potentielle augmente si la taille de position ne change pas.`;
    }
    return `Attention : à ${this.slStopEur} €, votre perte potentielle atteint ${loss} € (${this.slDistancePercent}%). Réfléchissez toujours au risque maximal acceptable avant d'entrer.`;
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
        return 'Cette mèche haute indique le prix le plus haut atteint pendant la période avant un reflux.';
      case 'LOWER_WICK':
        return 'Cette mèche basse indique le prix le plus bas atteint pendant la période avant un rebond.';
      case 'BODY':
        return 'Le corps représente l\'écart entre le prix d\'ouverture et le prix de clôture de la période.';
      case 'OPEN':
        return 'Le niveau d\'ouverture marque le premier prix négocié au début de la période.';
      case 'CLOSE':
        return this.candleType === 'BULLISH'
          ? 'La clôture est située au-dessus de l\'ouverture : les acheteurs ont terminé la période en position de force (indépendamment de la couleur configurée).'
          : 'La clôture est située en dessous de l\'ouverture : les vendeurs ont dominé la période (indépendamment de la couleur configurée).';
      default:
        return 'Cliquez sur une partie de la bougie (mèche, corps, ouverture ou clôture) pour découvrir son rôle.';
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
      this.selectedObLevelInfo = `Prix vendeur (Ask) à ${price.toFixed(2)} € : ${vol} unités disponibles. ${price === this.obAsks[0].price ? 'C\'est le meilleur prix vendeur disponible pour un acheteur immédiat.' : 'Ce niveau est exécuté seulement si le niveau inférieur est entièrement consommé.'}`;
    } else {
      this.selectedObLevelInfo = `Prix acheteur (Bid) à ${price.toFixed(2)} € : ${vol} unités demandées. ${price === this.obBids[0].price ? 'C\'est le meilleur prix acheteur disponible.' : 'Niveau d\'achat en attente plus bas dans le carnet.'}`;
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
