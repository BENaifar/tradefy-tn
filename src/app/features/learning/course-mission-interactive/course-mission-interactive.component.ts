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
    { id: 'HAMMER', label: 'Hammer', desc: 'Rejection of lower prices, long lower wick', isCorrect: true },
    { id: 'SHOOTING_STAR', label: 'Shooting Star', desc: 'Rejection of higher prices, upper wick', isCorrect: false },
    { id: 'DOJI', label: 'Neutral Doji', desc: 'Open equal to the close', isCorrect: false },
    { id: 'ENGULFING', label: 'Engulfing', desc: 'Body engulfing the previous candle', isCorrect: false }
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
    { id: 'BREAKOUT_CONFIRMED', label: 'Bullish breakout confirmed by volume', isCorrect: true },
    { id: 'PULLBACK_FAIL', label: 'Failed reversal without volume', isCorrect: false },
    { id: 'RANGING', label: 'Sideways consolidation with no direction', isCorrect: false }
  ];
  selectedDetective: string | null = null;

  // Mini-Game 5 : Buy, Sell or Wait
  decisionChoice: 'BUY' | 'SELL' | 'WAIT' | null = null;
  decisionRationale = '';

  // Mini-Game 6 : Spot the Error
  errorOptions = [
    { id: 'NO_STOP_LOSS', label: 'No protective Stop-Loss order at all', isCorrect: true },
    { id: 'WRONG_TIMEFRAME', label: 'Wrong timeframe', isCorrect: false },
    { id: 'SPREAD_TOO_LOW', label: 'Abnormally low spread', isCorrect: false }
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

    if (title.includes('stop') || title.includes('risque') || courseTitle.includes('risque') || title.includes('risk') || courseTitle.includes('risk')) {
      gameType = 'RISK_CHALLENGE';
    } else if (title.includes('support') || title.includes('résistance') || title.includes('resistance')) {
      gameType = 'DRAW_LINE';
    } else if (title.includes('bougie') || title.includes('chandelier') || title.includes('candle')) {
      gameType = 'CANDLE_GUESS';
    } else if (title.includes('tendance') || title.includes('breakout') || title.includes('cassure') || title.includes('trend')) {
      gameType = 'MARKET_DETECTIVE';
    } else if (title.includes('ordre') || title.includes('carnet') || title.includes('décision') || title.includes('decision') || title.includes('order')) {
      gameType = 'BUY_SELL_WAIT';
    } else {
      gameType = 'SPOT_ERROR';
    }

    this.missionConfig = {
      lessonId: this.lesson?.id || 1,
      courseTitle: this.lesson?.courseTitle || this.course?.title || 'Trading Academy',
      lessonTitle: this.lesson?.title || 'Learning Mission',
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
        return 'Crisis session: You manage a €10,000 team portfolio. The market is accelerating violently. Your golden rule is never to risk more than 2% per trade.';
      case 'DRAW_LINE':
        return 'Opening session: EUR/USD is oscillating in a well-defined technical channel. Institutional players are waiting for your support and resistance lines to place their limit orders.';
      case 'CANDLE_GUESS':
        return 'Market microstructure: An unusual candle has just closed on a strategic zone. Analyse its wicks and body to identify the message from buyers and sellers.';
      case 'MARKET_DETECTIVE':
        return 'Flow investigation: Volumes suddenly surge as a threshold is crossed. As an analyst, work out whether this is a genuine directional impulse or a false signal.';
      case 'BUY_SELL_WAIT':
        return 'Trading floor: Price is reaching a key zone just as macroeconomic data is released. What is the professional stance to take?';
      case 'SPOT_ERROR':
        return 'Trading audit: A junior trader on the team has submitted an order ticket that breaks the floor rules. Spot the critical violation right away.';
    }
  }

  private getObjectiveForGame(type: MiniGameType): string {
    switch (type) {
      case 'RISK_CHALLENGE':
        return 'Calculate the maximum allowed loss in euros to strictly follow the 2% rule.';
      case 'DRAW_LINE':
        return 'Identify and draw the support zone where buyers defend the price.';
      case 'CANDLE_GUESS':
        return 'Identify the candlestick pattern shown to anticipate how order flow will behave.';
      case 'MARKET_DETECTIVE':
        return 'Analyse the price-volume relationship to validate the technical setup.';
      case 'BUY_SELL_WAIT':
        return 'Decide between Buy, Sell or Wait, and justify your risk management.';
      case 'SPOT_ERROR':
        return 'Isolate the critical management error before the order is executed in the market.';
    }
  }

  get drawnMissionLevels(): CustomChartLevel[] {
    const out: CustomChartLevel[] = [];
    if (this.placedSupportPrice) {
      out.push({ price: this.placedSupportPrice, label: 'Support drawn', color: '#4ade80', dashed: false });
    }
    if (this.placedResistancePrice) {
      out.push({ price: this.placedResistancePrice, label: 'Resistance drawn', color: '#f59e0b', dashed: false });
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
          this.setSuccess('Excellent! The long lower wick shows buyers clearly rejecting the sellers.');
        } else {
          this.setError('Look at the length of the lower wick: it represents buyers rejecting lower prices.');
        }
        break;

      case 'DRAW_LINE':
        if (this.placedSupportPrice && Math.abs(this.placedSupportPrice - this.expectedSupport) < 0.0020) {
          this.setSuccess('Technical support located perfectly. Price bounced off the 1.0840 level three times.');
        } else {
          this.setError('Draw the support level at the recent lows where price bounced.');
        }
        break;

      case 'RISK_CHALLENGE':
        const expectedEuro = (this.userCapital * this.maxRiskPercent) / 100;
        if (this.userCalculatedRisk === expectedEuro) {
          this.setSuccess(`Perfect! 2% of €${this.userCapital} = €${expectedEuro}. That is your absolute maximum monetary risk on this trade.`);
        } else {
          this.setError(`Let us check the calculation: simply apply (€${this.userCapital} × ${this.maxRiskPercent}) / 100.`);
        }
        break;

      case 'MARKET_DETECTIVE':
        if (this.selectedDetective === 'BREAKOUT_CONFIRMED') {
          this.setSuccess('Spot on! The breakout above resistance comes with a surge in volume, confirming institutional buying.');
        } else {
          this.setError('Look closely at the volume panel below the impulse candle.');
        }
        break;

      case 'BUY_SELL_WAIT':
        if (this.decisionChoice === 'WAIT') {
          this.setSuccess('Remarkable discipline! During a high-volatility announcement, waiting for the spread to stabilise preserves capital.');
        } else {
          this.setError('Entering immediately during an impulsive wick exposes you to a high risk of slippage.');
        }
        break;

      case 'SPOT_ERROR':
        if (this.selectedError === 'NO_STOP_LOSS') {
          this.setSuccess('Critical error spotted! Trading without a Stop-Loss exposes you to unlimited risk in a gap or a counter-trend move.');
        } else {
          this.setError('Look for the number one survival rule of money management.');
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
    const hint = `Coach hint: For the mission "${this.missionConfig.objective}", focus on risk management and factual observation.`;
    this.voiceCopilot.speak(hint);
    this.coachPrompt.emit(hint);
  }

  private setSuccess(msg: string): void {
    this.validationStatus = 'CORRECT';
    this.validationFeedback = msg;
    this.voiceCopilot.speak('Mission completed! ' + msg);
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
