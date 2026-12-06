import { Component, EventEmitter, Input, OnChanges, OnInit, Output, SimpleChanges } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { VoiceCopilotService } from '../../../core/services/voice-copilot.service';
import { CustomChartLevel, TradingChartComponent } from '../../../shared/components/trading-chart/trading-chart.component';

export type MiniGameType = 'CANDLE_GUESS' | 'DRAW_LINE' | 'RISK_CHALLENGE' | 'MARKET_DETECTIVE' | 'BUY_SELL_WAIT' | 'SPOT_ERROR';

export interface LessonMissionConfig {
  lessonId: number;
  courseTitle: string;
  lessonTitle: string;
  gameType: MiniGameType;
  storytelling: string;
  objective: string;
  asset: string;
  currentPrice: number;
  chartSeedId: number;
}

@Component({
  selector: 'app-course-mission-interactive',
  standalone: true,
  imports: [CommonModule, FormsModule, TradingChartComponent],
  templateUrl: './course-mission-interactive.component.html',
  styleUrls: ['./course-mission-interactive.component.scss']
})
export class CourseMissionInteractiveComponent implements OnInit, OnChanges {
  @Input() lesson: any;
  @Input() course: any;
  @Output() completed = new EventEmitter<void>();
  @Output() coachPrompt = new EventEmitter<string>();

  missionConfig!: LessonMissionConfig;

  // Mini-Game 1 : Guess the Candle
  candleOptions = [
    { id: 'HAMMER', label: 'Marteau (Hammer)', desc: 'Rejet baissier, longue mèche basse', isCorrect: true },
    { id: 'SHOOTING_STAR', label: 'Étoile filante', desc: 'Rejet haussier, mèche haute', isCorrect: false },
    { id: 'DOJI', label: 'Doji neutre', desc: 'Ouverture égale à la clôture', isCorrect: false },
    { id: 'ENGULFING', label: 'Avalement', desc: 'Corps englobant la bougie précédente', isCorrect: false }
  ];
  selectedCandle: string | null = null;

  // Mini-Game 2 : Draw the Line (Support / Résistance)
  selectedLineLevel: 'SUPPORT' | 'RESISTANCE' | null = null;
  placedSupportPrice: number | null = null;
  placedResistancePrice: number | null = null;
  readonly expectedSupport = 1.0840;
  readonly expectedResistance = 1.0910;

  // Mini-Game 3 : Risk Challenge (Calcul strict)
  userCapital = 10000;
  maxRiskPercent = 2; // 2% = 200€
  userCalculatedRisk: number | null = null;
  userStopLossPips = 25;

  // Mini-Game 4 : Market Detective
  detectiveOptions = [
    { id: 'BREAKOUT_CONFIRMED', label: 'Cassure haussière avec confirmation de volume', isCorrect: true },
    { id: 'PULLBACK_FAIL', label: 'Échec de retournement sans volume', isCorrect: false },
    { id: 'RANGING', label: 'Consolidation horizontale sans direction', isCorrect: false }
  ];
  selectedDetective: string | null = null;

  // Mini-Game 5 : Buy, Sell or Wait
  decisionChoice: 'BUY' | 'SELL' | 'WAIT' | null = null;
  decisionRationale = '';

  // Mini-Game 6 : Spot the Error
  errorOptions = [
    { id: 'NO_STOP_LOSS', label: 'Absence totale d\'ordre Stop-Loss de protection', isCorrect: true },
    { id: 'WRONG_TIMEFRAME', label: 'Mauvaise unité de temps', isCorrect: false },
    { id: 'SPREAD_TOO_LOW', label: 'Spread anormalement faible', isCorrect: false }
  ];
  selectedError: string | null = null;

  // État de validation de mission
  validationStatus: 'IDLE' | 'CORRECT' | 'INCORRECT' = 'IDLE';
  validationFeedback = '';
  attemptsCount = 0;

  constructor(private voiceCopilot: VoiceCopilotService) {}

  ngOnInit(): void {
    this.setupMission();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['lesson'] && !changes['lesson'].firstChange) {
      this.resetMissionState();
      this.setupMission();
    }
  }

  private setupMission(): void {
    const title = (this.lesson?.title || '').toLowerCase();
    const courseTitle = (this.lesson?.courseTitle || this.course?.title || '').toLowerCase();

    let gameType: MiniGameType = 'CANDLE_GUESS';

    if (title.includes('stop') || title.includes('risque') || courseTitle.includes('risque')) {
      gameType = 'RISK_CHALLENGE';
    } else if (title.includes('support') || title.includes('résistance') || title.includes('resistance')) {
      gameType = 'DRAW_LINE';
    } else if (title.includes('bougie') || title.includes('chandelier') || title.includes('candle')) {
      gameType = 'CANDLE_GUESS';
    } else if (title.includes('tendance') || title.includes('breakout') || title.includes('cassure')) {
      gameType = 'MARKET_DETECTIVE';
    } else if (title.includes('ordre') || title.includes('carnet') || title.includes('décision') || title.includes('decision')) {
      gameType = 'BUY_SELL_WAIT';
    } else {
      gameType = 'SPOT_ERROR';
    }

    this.missionConfig = {
      lessonId: this.lesson?.id || 1,
      courseTitle: this.lesson?.courseTitle || this.course?.title || 'Trading Academy',
      lessonTitle: this.lesson?.title || 'Mission Pédagogique',
      gameType,
      storytelling: this.getStorytellingForGame(gameType),
      objective: this.getObjectiveForGame(gameType),
      asset: 'EUR/USD',
      currentPrice: 1.0880,
      chartSeedId: Math.max(1, (this.lesson?.id || 7) * 31)
    };
  }

  private getStorytellingForGame(type: MiniGameType): string {
    switch (type) {
      case 'RISK_CHALLENGE':
        return 'Session de crise : Vous gérez un portefeuille d\'équipe de 10 000 €. Le marché accélère violemment. Votre règle d\'or est de ne jamais risquer plus de 2% par opération.';
      case 'DRAW_LINE':
        return 'Séance d\'ouverture : Le cours EUR/USD oscille dans un couloir technique bien délimité. Les institutionnels attendent vos tracés de support et de résistance pour positionner leurs ordres limites.';
      case 'CANDLE_GUESS':
        return 'Microstructure de marché : Une bougie singulière vient de clôturer sur une zone stratégique. Analysez ses mèches et son corps pour identifier le message des acheteurs et des vendeurs.';
      case 'MARKET_DETECTIVE':
        return 'Enquête de flux : Les volumes explosent soudainement au franchissement d\'un seuil. En tant qu\'analyste, décelez si c\'est une réelle impulsion directionnelle ou un faux signal.';
      case 'BUY_SELL_WAIT':
        return 'Salle des marchés : Le cours arrive sur une zone clé en pleine publication de données macroéconomiques. Quelle est la posture professionnelle à adopter ?';
      case 'SPOT_ERROR':
        return 'Audit de trading : Un trader débutant de l\'équipe a soumis un ticket d\'ordre non conforme aux règles de la salle. Détectez immédiatement l\'infraction critique.';
    }
  }

  private getObjectiveForGame(type: MiniGameType): string {
    switch (type) {
      case 'RISK_CHALLENGE':
        return 'Calculez la perte maximale autorisée en euros pour respecter strictement la règle des 2%.';
      case 'DRAW_LINE':
        return 'Identifiez et tracez la zone de support où les acheteurs protègent le cours.';
      case 'CANDLE_GUESS':
        return 'Identifiez le motif de chandelier japonais présenté pour anticiper le comportement du flux.';
      case 'MARKET_DETECTIVE':
        return 'Analysez la corrélation prix-volume pour valider la configuration technique.';
      case 'BUY_SELL_WAIT':
        return 'Décidez entre Achat, Vente ou Observation en justifiant votre gestion du risque.';
      case 'SPOT_ERROR':
        return 'Isolez l\'erreur critique de gestion avant que l\'ordre ne soit exécuté sur le marché.';
    }
  }

  get drawnMissionLevels(): CustomChartLevel[] {
    const out: CustomChartLevel[] = [];
    if (this.placedSupportPrice) {
      out.push({ price: this.placedSupportPrice, label: 'Support tracé', color: '#4ade80', dashed: false });
    }
    if (this.placedResistancePrice) {
      out.push({ price: this.placedResistancePrice, label: 'Résistance tracée', color: '#f59e0b', dashed: false });
    }
    return out;
  }

  selectCandle(id: string): void {
    if (this.validationStatus === 'CORRECT') return;
    this.selectedCandle = id;
    this.validationStatus = 'IDLE';
  }

  placeSupportLine(): void {
    this.placedSupportPrice = 1.0845;
    this.validationStatus = 'IDLE';
  }

  placeResistanceLine(): void {
    this.placedResistancePrice = 1.0915;
    this.validationStatus = 'IDLE';
  }

  selectDetective(id: string): void {
    if (this.validationStatus === 'CORRECT') return;
    this.selectedDetective = id;
    this.validationStatus = 'IDLE';
  }

  selectDecision(choice: 'BUY' | 'SELL' | 'WAIT'): void {
    if (this.validationStatus === 'CORRECT') return;
    this.decisionChoice = choice;
    this.validationStatus = 'IDLE';
  }

  selectError(id: string): void {
    if (this.validationStatus === 'CORRECT') return;
    this.selectedError = id;
    this.validationStatus = 'IDLE';
  }

  validateMission(): void {
    this.attemptsCount++;

    switch (this.missionConfig.gameType) {
      case 'CANDLE_GUESS':
        if (this.selectedCandle === 'HAMMER') {
          this.setSuccess('Excellent ! La longue mèche basse montre un rejet net des vendeurs par les acheteurs.');
        } else {
          this.setError('Observez la longueur de la mèche inférieure : elle représente le rejet du prix par les acheteurs.');
        }
        break;

      case 'DRAW_LINE':
        if (this.placedSupportPrice && Math.abs(this.placedSupportPrice - this.expectedSupport) < 0.0020) {
          this.setSuccess('Support technique parfaitement localisé. Le niveau 1.0840 a servi de rebond à trois reprises.');
        } else {
          this.setError('Tracez le niveau de support sur les points bas récents où le prix a rebondi.');
        }
        break;

      case 'RISK_CHALLENGE':
        const expectedEuro = (this.userCapital * this.maxRiskPercent) / 100;
        if (this.userCalculatedRisk === expectedEuro) {
          this.setSuccess(`Parfait ! 2% de ${this.userCapital} € = ${expectedEuro} €. C'est votre risque monétaire maximal absolu sur ce trade.`);
        } else {
          this.setError(`Calcul à revoir : appliquez simplement (${this.userCapital} € × ${this.maxRiskPercent}) / 100.`);
        }
        break;

      case 'MARKET_DETECTIVE':
        if (this.selectedDetective === 'BREAKOUT_CONFIRMED') {
          this.setSuccess('Observation exacte ! La cassure au-dessus de la résistance s\'accompagne d\'une explosion de volume, confirmant l\'entrée institutionnelle.');
        } else {
          this.setError('Regardez attentivement le panneau des volumes sous la bougie d\'impulsion.');
        }
        break;

      case 'BUY_SELL_WAIT':
        if (this.decisionChoice === 'WAIT') {
          this.setSuccess('Discipline remarquable ! Lors d\'une forte annonce de volatilité, attendre la stabilisation du spread préserve le capital.');
        } else {
          this.setError('Entrer immédiatement pendant une mèche impulsive expose à un fort risque de slippage.');
        }
        break;

      case 'SPOT_ERROR':
        if (this.selectedError === 'NO_STOP_LOSS') {
          this.setSuccess('Faute critique détectée ! Trader sans Stop-Loss expose à un risque illimité en cas de gap ou de contre-tendance.');
        } else {
          this.setError('Cherchez la règle de survie numéro un du money management.');
        }
        break;
    }
  }

  retryMission(): void {
    this.validationStatus = 'IDLE';
    this.validationFeedback = '';
  }

  finishMission(): void {
    this.completed.emit();
  }

  askCoachHint(): void {
    const hint = `Indice Coach : Pour la mission "${this.missionConfig.objective}", concentrez-vous sur la gestion du risque et l\'observation factuelle.`;
    this.voiceCopilot.speak(hint);
    this.coachPrompt.emit(hint);
  }

  private setSuccess(msg: string): void {
    this.validationStatus = 'CORRECT';
    this.validationFeedback = msg;
    this.voiceCopilot.speak('Mission validée ! ' + msg);
  }

  private setError(msg: string): void {
    this.validationStatus = 'INCORRECT';
    this.validationFeedback = msg;
    this.voiceCopilot.speak(msg);
  }

  private resetMissionState(): void {
    this.selectedCandle = null;
    this.placedSupportPrice = null;
    this.placedResistancePrice = null;
    this.userCalculatedRisk = null;
    this.selectedDetective = null;
    this.decisionChoice = null;
    this.decisionRationale = '';
    this.selectedError = null;
    this.validationStatus = 'IDLE';
    this.validationFeedback = '';
    this.attemptsCount = 0;
  }
}
