import {
  AfterViewInit,
  ChangeDetectorRef,
  Component,
  ElementRef,
  EventEmitter,
  Input,
  OnChanges,
  OnDestroy,
  Output,
  SimpleChanges,
  ViewChild
} from '@angular/core';
import { CommonModule } from '@angular/common';
import {
  CandlestickSeries,
  ColorType,
  CrosshairMode,
  IChartApi,
  IPriceLine,
  ISeriesApi,
  LineStyle,
  Time,
  UTCTimestamp,
  createChart
} from 'lightweight-charts';
import { CoopDecisionFeedback } from '../../../../core/models/trading-room.model';
import { VoiceCopilotService } from '../../../../core/services/voice-copilot.service';
import { generateScenarioChartData } from '../../../../shared/components/trading-chart/trading-chart-generator';
import { Candle } from '../../../../shared/components/trading-chart/trading-chart.types';

@Component({
  selector: 'app-trade-decision-replay',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './trade-decision-replay.component.html',
  styleUrls: ['./trade-decision-replay.component.scss']
})
export class TradeDecisionReplayComponent implements AfterViewInit, OnChanges, OnDestroy {
  @Input() snapshot!: CoopDecisionFeedback;
  @Input() asset = 'EUR/USD';
  @Input() chartSeedId = 77;
  @Output() closeReplay = new EventEmitter<void>();
  @Output() openMiniLesson = new EventEmitter<string>();
  @Output() openRemediation = new EventEmitter<string>();

  @ViewChild('replayChartBox', { static: false }) chartContainerRef?: ElementRef<HTMLDivElement>;

  currentScene = 1; // 1..5
  readonly totalScenes = 5;
  isPlaying = false;
  voiceEnabled = false;
  reducedMotion = false;
  coachNarration = '';

  readonly sceneTitles: Record<number, string> = {
    1: 'Scène 1 — Avant la décision',
    2: 'Scène 2 — Décision de l’équipe',
    3: 'Scène 3 — Évolution du marché',
    4: 'Scène 4 — Conséquence réelle',
    5: 'Scène 5 — Ce qu’il faut retenir'
  };

  private chart: IChartApi | null = null;
  private candleSeries: ISeriesApi<'Candlestick', Time> | null = null;
  private entryLine: IPriceLine | null = null;
  private stopLossLine: IPriceLine | null = null;
  private resizeObserver: ResizeObserver | null = null;

  private beforeCandles: Candle[] = [];
  private afterCandles: Candle[] = [];
  private revealedCount = 0;

  private sceneTimer: any = null;
  private candleTimer: any = null;
  private viewReady = false;

  constructor(
    private voiceCopilot: VoiceCopilotService,
    private cd: ChangeDetectorRef
  ) {
    if (typeof window !== 'undefined' && window.matchMedia) {
      this.reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    }
  }

  ngAfterViewInit(): void {
    this.viewReady = true;
    this.initChartAndData();
    this.goToScene(1, true);
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (this.viewReady && (changes['snapshot'] || changes['chartSeedId'])) {
      this.stopAllTimersAndVoice();
      this.prepareCandlesFromDeterministicEngine();
      this.goToScene(1, true);
    }
  }

  // ==================== CONTROLS ====================

  play(): void {
    if (this.currentScene >= this.totalScenes) {
      this.replayFromStart();
      return;
    }
    this.isPlaying = true;
    this.scheduleCurrentScene();
    this.cd.detectChanges();
  }

  pause(): void {
    this.isPlaying = false;
    this.clearTimers();
    this.voiceCopilot.stopSpeaking();
    this.cd.detectChanges();
  }

  replayFromStart(): void {
    this.stopAllTimersAndVoice();
    this.goToScene(1, true);
  }

  skipToEnd(): void {
    this.stopAllTimersAndVoice();
    this.revealedCount = this.afterCandles.length;
    this.renderCandlesOnChart();
    this.goToScene(5, false);
  }

  prevScene(): void {
    if (this.currentScene <= 1) return;
    this.stopAllTimersAndVoice();
    this.goToScene(this.currentScene - 1, false);
  }

  nextScene(): void {
    if (this.currentScene >= this.totalScenes) return;
    this.stopAllTimersAndVoice();
    this.goToScene(this.currentScene + 1, false);
  }

  toggleVoice(): void {
    this.voiceEnabled = !this.voiceEnabled;
    if (!this.voiceEnabled) {
      this.voiceCopilot.stopSpeaking();
    } else {
      this.speakNarration(this.coachNarration);
    }
    this.cd.detectChanges();
  }

  // ==================== SCENE ENGINE ====================

  private goToScene(scene: number, autoPlay: boolean): void {
    this.currentScene = Math.max(1, Math.min(this.totalScenes, scene));
    this.coachNarration = this.buildSceneNarration(this.currentScene);

    if (this.currentScene < 3) {
      this.revealedCount = 0;
      this.renderCandlesOnChart();
    } else if (this.currentScene === 3) {
      if (this.reducedMotion) {
        this.revealedCount = this.afterCandles.length;
        this.renderCandlesOnChart();
      } else {
        this.revealedCount = 0;
        this.renderCandlesOnChart();
        this.animateAfterCandles();
      }
    } else {
      this.revealedCount = this.afterCandles.length;
      this.renderCandlesOnChart();
    }

    this.updatePriceLines();
    if (this.voiceEnabled) {
      this.speakNarration(this.coachNarration);
    }

    this.isPlaying = autoPlay && this.currentScene < this.totalScenes;
    if (this.isPlaying && this.currentScene !== 3) {
      this.scheduleCurrentScene();
    }
    this.cd.detectChanges();
  }

  private scheduleCurrentScene(): void {
    this.clearTimers();
    if (!this.isPlaying) return;

    if (this.currentScene === 3 && this.revealedCount < this.afterCandles.length && !this.reducedMotion) {
      this.animateAfterCandles();
      return;
    }

    const durationMs = this.reducedMotion ? 1600 : 2800;
    this.sceneTimer = setTimeout(() => {
      if (!this.isPlaying) return;
      if (this.currentScene < this.totalScenes) {
        this.goToScene(this.currentScene + 1, true);
      } else {
        this.isPlaying = false;
        this.cd.detectChanges();
      }
    }, durationMs);
  }

  private animateAfterCandles(): void {
    if (this.candleTimer) clearInterval(this.candleTimer);
    this.candleTimer = setInterval(() => {
      if (this.revealedCount < this.afterCandles.length) {
        this.revealedCount++;
        this.renderCandlesOnChart();
        this.cd.detectChanges();
      } else {
        clearInterval(this.candleTimer);
        this.candleTimer = null;
        if (this.isPlaying) {
          this.sceneTimer = setTimeout(() => {
            if (this.isPlaying && this.currentScene === 3) {
              this.goToScene(4, true);
            }
          }, 1200);
        }
      }
    }, 340);
  }

  // ==================== DATA & CHART ====================

  private initChartAndData(): void {
    const container = this.chartContainerRef?.nativeElement;
    if (!container) return;

    this.prepareCandlesFromDeterministicEngine();

    this.chart = createChart(container, {
      layout: {
        background: { type: ColorType.Solid, color: '#080a0e' },
        textColor: '#94a3b8',
        fontSize: 11,
        fontFamily: "'Inter', -apple-system, BlinkMacSystemFont, sans-serif",
        attributionLogo: false
      },
      grid: {
        vertLines: { color: 'rgba(255, 255, 255, 0.035)', style: LineStyle.Dotted },
        horzLines: { color: 'rgba(255, 255, 255, 0.035)', style: LineStyle.Dotted }
      },
      crosshair: {
        mode: CrosshairMode.Normal,
        vertLine: { labelBackgroundColor: '#1a1e26' },
        horzLine: { labelBackgroundColor: '#1a1e26' }
      },
      rightPriceScale: {
        borderColor: 'rgba(255, 255, 255, 0.1)',
        scaleMargins: { top: 0.14, bottom: 0.16 }
      },
      timeScale: { borderColor: 'rgba(255, 255, 255, 0.1)', timeVisible: true },
      width: container.clientWidth || 620,
      height: 300
    });

    this.candleSeries = this.chart.addSeries(CandlestickSeries, {
      upColor: '#089981',
      downColor: '#f23645',
      borderVisible: true,
      borderUpColor: '#089981',
      borderDownColor: '#f23645',
      wickUpColor: '#089981',
      wickDownColor: '#f23645'
    });

    this.resizeObserver = new ResizeObserver((entries) => {
      for (const entry of entries) {
        if (this.chart && entry.contentRect.width > 0) {
          this.chart.applyOptions({ width: entry.contentRect.width });
        }
      }
    });
    this.resizeObserver.observe(container);
    this.renderCandlesOnChart();
  }

  private prepareCandlesFromDeterministicEngine(): void {
    if (!this.snapshot) return;
    const step = Math.max(1, this.snapshot.stepIndex || 1);
    const full = generateScenarioChartData(
      this.asset,
      this.snapshot.executedPrice || this.snapshot.priceBefore || 1.088,
      step,
      this.snapshot.stepSituation || '',
      this.chartSeedId
    );
    const splitIndex = Math.max(10, full.candles.length - 6);
    this.beforeCandles = full.candles.slice(0, splitIndex);
    this.afterCandles = full.candles.slice(splitIndex);
    this.revealedCount = 0;
  }

  private renderCandlesOnChart(): void {
    if (!this.candleSeries) return;
    const visible = [...this.beforeCandles, ...this.afterCandles.slice(0, this.revealedCount)];
    const mapped = visible.map((c) => ({
      time: c.time as UTCTimestamp,
      open: c.open,
      high: c.high,
      low: c.low,
      close: c.close
    }));
    this.candleSeries.setData(mapped);
    this.chart?.timeScale().fitContent();
  }

  private updatePriceLines(): void {
    if (!this.candleSeries || !this.snapshot) return;
    if (this.entryLine) {
      this.candleSeries.removePriceLine(this.entryLine);
      this.entryLine = null;
    }
    if (this.stopLossLine) {
      this.candleSeries.removePriceLine(this.stopLossLine);
      this.stopLossLine = null;
    }

    const entryPrice = this.snapshot.executedPrice || this.snapshot.priceBefore;
    if (entryPrice) {
      this.entryLine = this.candleSeries.createPriceLine({
        price: entryPrice,
        color: '#c7cbd1',
        lineWidth: 1,
        lineStyle: LineStyle.Dashed,
        axisLabelVisible: true,
        title: `Entrée (${this.snapshot.action})`
      });
    }

    if (this.snapshot.stopLoss && entryPrice && this.snapshot.action !== 'HOLD') {
      const offset = this.snapshot.action === 'SHORT_PERCENT' ? 1.003 : 0.997;
      this.stopLossLine = this.candleSeries.createPriceLine({
        price: Number((entryPrice * offset).toFixed(4)),
        color: '#089981',
        lineWidth: 1,
        lineStyle: LineStyle.Dotted,
        axisLabelVisible: true,
        title: 'SL'
      });
    }
  }

  // ==================== COACH NARRATION ====================

  private buildSceneNarration(scene: number): string {
    const s = this.snapshot;
    if (!s) return '';
    const pnlAbs = Math.abs(s.stepPnl || 0).toFixed(2);
    const pnlText = (s.stepPnl || 0) >= 0 ? `un gain simulé de +${pnlAbs} €` : `une perte simulée de ${pnlAbs} €`;

    switch (scene) {
      case 1:
        return `Voici l'état du marché sur ${this.asset} au prix de ${(s.priceBefore || s.executedPrice || 0).toFixed(4)} juste avant votre décision d'équipe.`;
      case 2:
        return `${s.traderPseudo || 'Le Trader'} a proposé ${s.capitalPercent || 0}% du capital (${s.action})${s.stopLoss ? ' avec Stop-Loss' : ' sans Stop-Loss'}, validé par ${s.riskManagerPseudo || 'le Risk Manager'}.`;
      case 3:
        return `Observons maintenant l'évolution progressive des bougies sur le graphique après l'exécution.`;
      case 4:
        return `Le simulateur a calculé ${pnlText}. Votre capital d'équipe est passé de ${(s.capitalBefore || 0).toFixed(2)} € à ${(s.currentBalance || 0).toFixed(2)} €.`;
      case 5:
        return `${s.learnedConceptDetail || s.explanation}`;
      default:
        return '';
    }
  }

  private speakNarration(text: string): void {
    if (!text) return;
    this.voiceCopilot.stopSpeaking();
    this.voiceCopilot.speak(text);
  }

  getSuggestedMiniLesson(): string {
    if (!this.snapshot) return 'STOP_LOSS';
    if (this.snapshot.evaluatedRule === 'NO_STOP_LOSS') return 'STOP_LOSS';
    if (this.snapshot.evaluatedRule === 'PANIC_SELL') return 'ORDER_BOOK';
    return 'CANDLES';
  }

  private clearTimers(): void {
    if (this.sceneTimer) {
      clearTimeout(this.sceneTimer);
      this.sceneTimer = null;
    }
    if (this.candleTimer) {
      clearInterval(this.candleTimer);
      this.candleTimer = null;
    }
  }

  private stopAllTimersAndVoice(): void {
    this.isPlaying = false;
    this.clearTimers();
    this.voiceCopilot.stopSpeaking();
  }

  ngOnDestroy(): void {
    this.stopAllTimersAndVoice();
    this.resizeObserver?.disconnect();
    this.chart?.remove();
    this.chart = null;
  }
}
