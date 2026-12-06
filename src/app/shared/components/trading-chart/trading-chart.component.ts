import {
  Component,
  Input,
  OnChanges,
  SimpleChanges,
  ElementRef,
  ViewChild,
  AfterViewInit,
  OnDestroy,
  NgZone,
  Output,
  EventEmitter
} from '@angular/core';
import { CommonModule } from '@angular/common';
import {
  createChart,
  IChartApi,
  ISeriesApi,
  CandlestickSeries,
  HistogramSeries,
  LineSeries,
  ColorType,
  LineStyle,
  CrosshairMode,
  IPriceLine,
  createSeriesMarkers,
  ISeriesMarkersPluginApi,
  SeriesMarker,
  Time,
  UTCTimestamp
} from 'lightweight-charts';
import {
  Candle,
  ChartContext,
  ChartLevel,
  FinancialTermGlossary,
  PedagogicalAnnotation,
  PedagogicalLevel,
  Timeframe
} from './trading-chart.types';
import { generateLiveCoopChartData, generateScenarioChartData } from './trading-chart-generator';

export interface CustomChartLevel {
  price: number;
  label: string;
  color?: string;
  dashed?: boolean;
}

const FINANCIAL_GLOSSARY: Record<string, FinancialTermGlossary> = {
  OHLC: {
    key: 'OHLC',
    label: 'Données OHLC (Open / High / Low / Close)',
    summary: 'Quatre prix clés d’une bougie : Ouverture (O), Plus Haut (H), Plus Bas (L) et Clôture (C).',
    interpretation: 'Comparez la clôture (C) aux extrêmes (H/L) pour mesurer la domination finale des acheteurs ou des vendeurs.'
  },
  EMA: {
    key: 'EMA',
    label: 'Moyennes Mobiles Exponentielles (EMA 20 & EMA 50)',
    summary: 'Courbes lissant le prix en pondérant davantage les dernières clôtures pour révéler la tendance dynamique.',
    interpretation: 'Lorsque EMA 20 reste au-dessus de EMA 50 avec pente régulière, la structure de fond est généralement haussière.'
  },
  VOLUME: {
    key: 'VOLUME',
    label: 'Volume d’Échanges',
    summary: 'Nombre de contrats ou unités échangées sur chaque bougie.',
    interpretation: 'Un franchissement accompagné d’un pic de volume valide l’engagement des opérateurs ; un mouvement sans volume reste fragile.'
  },
  LEVELS: {
    key: 'LEVELS',
    label: 'Zones de Support (S1) & Résistance (R1)',
    summary: 'Seuils horizontaux où le carnet d’ordres concentre historiquement des acheteurs (Support) ou des vendeurs (Résistance).',
    interpretation: 'Observez la réaction des mèches et des volumes à l’approche du seuil avant d’anticiper un rebond ou une cassure.'
  },
  WICK: {
    key: 'WICK',
    label: 'Mèche (Ombre) & Rejet de Prix',
    summary: 'Segment fin au-dessus ou en dessous du corps traduisant une incursion refusée en séance.',
    interpretation: 'Une longue mèche face à une zone clé signale une absorption des ordres adverses par le camp opposé.'
  }
};

@Component({
  selector: 'app-trading-chart',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './trading-chart.component.html',
  styleUrls: ['./trading-chart.component.scss']
})
export class TradingChartComponent implements AfterViewInit, OnChanges, OnDestroy {
  @Input() asset: string = 'EUR/USD';
  @Input() currentPrice: number = 1.0850;
  @Input() stepIndex: number = 1;
  @Input() totalSteps: number = 3;
  @Input() situation: string = '';
  @Input() sessionId: number = 1;
  @Input() scenarioTitle: string = '';
  @Input() activeHighlight: string | null = null;
  @Input() chartHeight: number = 520;
  @Input() entryPrice: number | null = null;
  @Input() exitPrice: number | null = null;
  @Input() stopLossPrice: number | null = null;
  @Input() customLevels: CustomChartLevel[] = [];
  @Input() chartContext: ChartContext = 'simulator';
  @Input() pedagogicalLevel: PedagogicalLevel | null = null;
  @Input() revealAnswers: boolean = true;
  @Input() coachEnabled: boolean = false;
  @Input() revealMode: 'instant' | 'animate' = 'instant';
  @Input() revealPaused: boolean = false;
  @Input() revealTrigger: number = 0;
  @Input() workspaceCompact: boolean = false;
  @Input() pricePickerActive: 'SL' | 'TP' | null = null;
  @Input() livePrices: number[] = [];
  @Input() liveTickIndex: number = 0;

  @Output() revealComplete = new EventEmitter<void>();
  @Output() askCoach = new EventEmitter<string>();
  @Output() priceSelected = new EventEmitter<{ target: 'SL' | 'TP'; price: number }>();

  @ViewChild('chartCanvasContainer', { static: false }) chartContainerRef!: ElementRef<HTMLDivElement>;

  candles: Candle[] = [];
  levels: ChartLevel[] = [];
  annotations: PedagogicalAnnotation[] = [];
  precision: number = 4;

  // Instances TradingView Lightweight Charts
  private chart: IChartApi | null = null;
  private candlestickSeries: ISeriesApi<'Candlestick', Time> | null = null;
  private volumeSeries: ISeriesApi<'Histogram', Time> | null = null;
  private ema20Series: ISeriesApi<'Line', Time> | null = null;
  private ema50Series: ISeriesApi<'Line', Time> | null = null;
  private markersPlugin: ISeriesMarkersPluginApi<Time> | null = null;
  private supportLine: IPriceLine | null = null;
  private resistanceLine: IPriceLine | null = null;
  private currentPriceLine: IPriceLine | null = null;
  private missionEntryLine: IPriceLine | null = null;
  private missionStopLine: IPriceLine | null = null;
  private missionExitLine: IPriceLine | null = null;
  private customPriceLines: IPriceLine[] = [];
  private resizeObserver: ResizeObserver | null = null;
  private revealTimer: any = null;
  private revealIndex = 0;

  // Contrôles UI & Enrichissement progressif
  selectedTimeframe: Timeframe = '5m';
  activeLevel: PedagogicalLevel = 'analysis';
  showOhlc: boolean = true;
  showLevels: boolean = true;
  showGuidance: boolean = true;
  showVolume: boolean = true;
  showEma20: boolean = true;
  showEma50: boolean = false;
  indicatorsMenuOpen: boolean = false;
  analysisToolsMenuOpen: boolean = false;
  activeGlossaryTerm: FinancialTermGlossary | null = null;

  readonly timeframes: Timeframe[] = ['1m', '5m', '15m', '1h'];
  readonly glossaryKeys: Array<{ key: string; shortLabel: string }> = [
    { key: 'OHLC', shortLabel: 'OHLC' },
    { key: 'LEVELS', shortLabel: 'S/R' },
    { key: 'EMA', shortLabel: 'EMA' },
    { key: 'VOLUME', shortLabel: 'Volume' },
    { key: 'WICK', shortLabel: 'Mèche' }
  ];

  // HUD OHLC
  hoveredCandle: Candle | null = null;

  constructor(private ngZone: NgZone) {
    this.applyContextualDefaults();
  }

  ngAfterViewInit(): void {
    this.applyContextualDefaults();
    this.refreshChartData();
    this.initTradingViewChart();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['chartContext'] || changes['pedagogicalLevel'] || changes['workspaceCompact']) {
      this.applyContextualDefaults();
      if (this.chart) {
        this.updateChartData();
      }
    }

    if (changes['revealAnswers'] && this.chart) {
      this.updateMarkers();
    }

    if (
      changes['currentPrice'] ||
      changes['stepIndex'] ||
      changes['asset'] ||
      changes['situation'] ||
      changes['sessionId'] ||
      changes['livePrices'] ||
      changes['liveTickIndex']
    ) {
      const onlyLiveTickMoved =
        this.chart &&
        this.candles.length > 0 &&
        !changes['stepIndex'] &&
        !changes['asset'] &&
        !changes['sessionId'] &&
        (changes['livePrices'] || changes['liveTickIndex'] || changes['currentPrice']);
      this.refreshChartData();
      if (this.chart) {
        this.updateChartData(!onlyLiveTickMoved);
      }
    }

    if (
      (changes['entryPrice'] ||
        changes['exitPrice'] ||
        changes['stopLossPrice'] ||
        changes['customLevels']) &&
      this.chart
    ) {
      this.updatePriceLines();
    }

    if (changes['revealTrigger'] && !changes['revealTrigger'].firstChange && this.chart) {
      if (this.revealMode === 'animate') {
        this.startProgressiveReveal();
      } else {
        this.updateChartData();
      }
    } else if (changes['revealMode'] && !changes['revealMode'].firstChange && this.chart) {
      if (this.revealMode === 'animate') {
        this.startProgressiveReveal();
      } else {
        this.stopProgressiveReveal();
        this.updateChartData();
      }
    }

    if (changes['chartHeight'] && this.chart) {
      this.chart.applyOptions({ height: this.chartHeight || 520 });
    }

    if (changes['activeHighlight'] && this.chart) {
      this.applyCoachHighlight();
    }
  }

  private applyContextualDefaults(): void {
    const resolvedLevel: PedagogicalLevel =
      this.pedagogicalLevel ??
      (this.chartContext === 'quiz' || this.chartContext === 'mission'
        ? 'essential'
        : this.chartContext === 'simulator' || this.chartContext === 'coop' || this.chartContext === 'arena'
          ? 'pro'
          : 'analysis');

    this.applyPresetForLevel(resolvedLevel, false);
  }

  setPedagogicalLevel(level: PedagogicalLevel): void {
    this.applyPresetForLevel(level, true);
  }

  private applyPresetForLevel(level: PedagogicalLevel, redraw: boolean): void {
    this.activeLevel = level;
    if (level === 'essential') {
      this.showOhlc = !this.workspaceCompact;
      this.showVolume = this.chartContext !== 'quiz';
      this.showLevels = this.chartContext === 'course' || this.customLevels.length > 0;
      this.showEma20 = false;
      this.showEma50 = false;
      this.showGuidance = !this.workspaceCompact && this.chartContext !== 'arena';
    } else if (level === 'analysis') {
      this.showOhlc = true;
      this.showVolume = true;
      this.showLevels = true;
      this.showEma20 = true;
      this.showEma50 = false;
      this.showGuidance = !this.workspaceCompact;
    } else {
      this.showOhlc = true;
      this.showVolume = true;
      this.showLevels = true;
      this.showEma20 = true;
      this.showEma50 = true;
      this.showGuidance = this.chartContext !== 'arena';
    }

    if (redraw && this.chart) {
      this.updateChartData();
    }
  }

  refreshChartData(): void {
    const useLiveCoopStream = this.chartContext === 'coop' && this.livePrices && this.livePrices.length > 0;
    const generated = useLiveCoopStream
      ? generateLiveCoopChartData(
          this.asset,
          this.livePrices,
          this.stepIndex,
          this.situation,
          this.sessionId,
          this.selectedTimeframe
        )
      : generateScenarioChartData(
          this.asset,
          this.currentPrice,
          this.stepIndex,
          this.situation,
          this.sessionId,
          this.selectedTimeframe
        );

    this.candles = generated.candles;
    this.levels = generated.levels;
    this.annotations = generated.annotations;
    this.precision = generated.precision;
    this.hoveredCandle = this.candles[this.candles.length - 1] || null;
  }

  private initTradingViewChart(): void {
    if (!this.chartContainerRef?.nativeElement) return;

    this.ngZone.runOutsideAngular(() => {
      const container = this.chartContainerRef.nativeElement;

      this.chart = createChart(container, {
        width: container.clientWidth || 900,
        height: this.chartHeight || 520,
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
          vertLine: {
            color: 'rgba(255, 255, 255, 0.28)',
            width: 1,
            style: LineStyle.Dashed,
            labelBackgroundColor: '#1a1e26'
          },
          horzLine: {
            color: 'rgba(255, 255, 255, 0.28)',
            width: 1,
            style: LineStyle.Dashed,
            labelBackgroundColor: '#1a1e26'
          }
        },
        rightPriceScale: {
          borderColor: 'rgba(255, 255, 255, 0.1)',
          scaleMargins: {
            top: 0.12,
            bottom: 0.24
          },
          autoScale: true
        },
        timeScale: {
          borderColor: 'rgba(255, 255, 255, 0.1)',
          timeVisible: true,
          secondsVisible: false,
          barSpacing: 13,
          minBarSpacing: 6
        },
        handleScroll: {
          mouseWheel: true,
          pressedMouseMove: true,
          horzTouchDrag: true,
          vertTouchDrag: true
        },
        handleScale: {
          axisPressedMouseMove: true,
          mouseWheel: true,
          pinch: true
        }
      });

      // 1. Chandeliers japonais institutionnels
      this.candlestickSeries = this.chart.addSeries(CandlestickSeries, {
        upColor: '#089981',
        downColor: '#f23645',
        borderVisible: true,
        borderUpColor: '#089981',
        borderDownColor: '#f23645',
        wickUpColor: '#089981',
        wickDownColor: '#f23645',
        priceFormat: {
          type: 'price',
          precision: this.precision,
          minMove: 1 / Math.pow(10, this.precision)
        }
      });

      // 2. Volume (zéro badge superflu sur l'axe des prix pour éviter toute collision avec Support)
      this.volumeSeries = this.chart.addSeries(HistogramSeries, {
        priceFormat: { type: 'volume' },
        priceScaleId: '',
        lastValueVisible: false,
        priceLineVisible: false
      });
      this.volumeSeries.priceScale().applyOptions({
        scaleMargins: {
          top: 0.80,
          bottom: 0
        }
      });

      // 3. Moyennes Mobiles Exponentielles (zéro surcharge sur l'axe des prix)
      this.ema20Series = this.chart.addSeries(LineSeries, {
        color: '#c7cbd1',
        lineWidth: 2,
        priceLineVisible: false,
        lastValueVisible: false,
        crosshairMarkerVisible: true
      });

      this.ema50Series = this.chart.addSeries(LineSeries, {
        color: '#f59e0b',
        lineWidth: 2,
        priceLineVisible: false,
        lastValueVisible: false,
        crosshairMarkerVisible: true
      });

      this.updateChartData();

      // Crosshair -> fenêtre OHLC temps réel
      this.chart.subscribeCrosshairMove(param => {
        this.ngZone.run(() => {
          if (!param || !param.time || !param.seriesData || !this.candlestickSeries) {
            this.hoveredCandle = this.candles[this.candles.length - 1] || null;
            return;
          }

          const bar = param.seriesData.get(this.candlestickSeries) as any;
          if (bar) {
            const timeNum = Number(param.time);
            const found = this.candles.find(c => c.time === timeNum);
            this.hoveredCandle = {
              index: found ? found.index : 0,
              time: timeNum,
              timeStr: found ? found.timeStr : '',
              open: bar.open,
              high: bar.high,
              low: bar.low,
              close: bar.close,
              volume: found ? found.volume : 0,
              isBullish: bar.close >= bar.open
            };
          }
        });
      });

      this.chart.subscribeClick(param => {
        if (!this.pricePickerActive || !param?.point || !this.candlestickSeries) {
          return;
        }
        const clickedPrice = this.candlestickSeries.coordinateToPrice(param.point.y);
        if (clickedPrice !== null && clickedPrice !== undefined && Number.isFinite(Number(clickedPrice)) && Number(clickedPrice) > 0) {
          const rounded = Number(Number(clickedPrice).toFixed(this.precision));
          const target = this.pricePickerActive;
          this.ngZone.run(() => {
            this.priceSelected.emit({ target, price: rounded });
          });
        }
      });

      this.resizeObserver = new ResizeObserver(entries => {
        if (!entries || entries.length === 0 || !this.chart) return;
        const { width } = entries[0].contentRect;
        if (width > 0) {
          this.chart.applyOptions({ width });
        }
      });
      this.resizeObserver.observe(container);
    });
  }

  private updateChartData(shouldFitContent = true): void {
    if (!this.candlestickSeries || !this.chart) return;
    if (this.revealMode === 'animate' && !this.prefersReducedMotion() && this.candles.length > 10) {
      this.startProgressiveReveal();
      return;
    }
    this.stopProgressiveReveal();

    this.candlestickSeries.applyOptions({
      priceFormat: {
        type: 'price',
        precision: this.precision,
        minMove: 1 / Math.pow(10, this.precision)
      }
    });

    this.candlestickSeries.setData(
      this.candles.map(c => ({
        time: c.time as UTCTimestamp,
        open: c.open,
        high: c.high,
        low: c.low,
        close: c.close
      }))
    );

    if (this.volumeSeries) {
      this.volumeSeries.setData(
        this.showVolume
          ? this.candles.map(c => ({
              time: c.time as UTCTimestamp,
              value: c.volume,
              color: c.isBullish ? 'rgba(8, 153, 129, 0.34)' : 'rgba(242, 54, 69, 0.34)'
            }))
          : []
      );
    }

    if (this.ema20Series) {
      this.ema20Series.setData(this.showEma20 ? this.calculateEMA(this.candles, 14) : []);
    }

    if (this.ema50Series) {
      this.ema50Series.setData(this.showEma50 ? this.calculateEMA(this.candles, 25) : []);
    }

    this.updatePriceLines();
    this.updateMarkers();
    if (shouldFitContent) {
      this.chart.timeScale().fitContent();
    } else {
      this.chart.timeScale().scrollToRealTime();
    }
  }

  private updatePriceLines(): void {
    if (!this.candlestickSeries) return;

    const removeLine = (line: IPriceLine | null) => {
      if (line) {
        try { this.candlestickSeries?.removePriceLine(line); } catch {}
      }
    };

    removeLine(this.supportLine);
    removeLine(this.resistanceLine);
    removeLine(this.currentPriceLine);
    removeLine(this.missionEntryLine);
    removeLine(this.missionStopLine);
    removeLine(this.missionExitLine);
    this.supportLine = null;
    this.resistanceLine = null;
    this.currentPriceLine = null;
    this.missionEntryLine = null;
    this.missionStopLine = null;
    this.missionExitLine = null;

    for (const cLine of this.customPriceLines) {
      removeLine(cLine);
    }
    this.customPriceLines = [];

    if (this.showLevels) {
      const support = this.levels.find(l => l.type === 'SUPPORT');
      const resistance = this.levels.find(l => l.type === 'RESISTANCE');

      if (support) {
        this.supportLine = this.candlestickSeries.createPriceLine({
          price: support.price,
          color: '#c7cbd1',
          lineWidth: 1,
          lineStyle: LineStyle.Dashed,
          axisLabelVisible: true,
          title: support.shortLabel || 'S1'
        });
      }

      if (resistance) {
        this.resistanceLine = this.candlestickSeries.createPriceLine({
          price: resistance.price,
          color: '#f59e0b',
          lineWidth: 1,
          lineStyle: LineStyle.Dashed,
          axisLabelVisible: true,
          title: resistance.shortLabel || 'R1'
        });
      }

      // Ligne discrète du dernier cours sans dupliquer le label natif sur l'axe Y
      this.currentPriceLine = this.candlestickSeries.createPriceLine({
        price: this.currentPrice,
        color: 'rgba(8, 153, 129, 0.55)',
        lineWidth: 1,
        lineStyle: LineStyle.Solid,
        axisLabelVisible: false,
        title: ''
      });
    }

    if (this.entryPrice !== null && this.entryPrice > 0) {
      this.missionEntryLine = this.candlestickSeries.createPriceLine({
        price: this.entryPrice,
        color: '#f4f6f8',
        lineWidth: 1,
        lineStyle: LineStyle.Dashed,
        axisLabelVisible: true,
        title: 'Entrée'
      });
    }

    if (this.stopLossPrice !== null && this.stopLossPrice > 0) {
      this.missionStopLine = this.candlestickSeries.createPriceLine({
        price: this.stopLossPrice,
        color: '#f23645',
        lineWidth: 1,
        lineStyle: LineStyle.Dotted,
        axisLabelVisible: true,
        title: 'SL'
      });
    }

    if (this.exitPrice !== null && this.exitPrice > 0) {
      this.missionExitLine = this.candlestickSeries.createPriceLine({
        price: this.exitPrice,
        color: '#f59e0b',
        lineWidth: 1,
        lineStyle: LineStyle.Solid,
        axisLabelVisible: true,
        title: 'Exéc.'
      });
    }

    for (const cl of this.customLevels || []) {
      if (cl.price > 0) {
        const line = this.candlestickSeries.createPriceLine({
          price: cl.price,
          color: cl.color || '#f4f6f8',
          lineWidth: 2,
          lineStyle: cl.dashed === false ? LineStyle.Solid : LineStyle.Dashed,
          axisLabelVisible: true,
          title: cl.label
        });
        this.customPriceLines.push(line);
      }
    }
  }

  private updateMarkers(): void {
    if (!this.candlestickSeries) return;

    // En mode évaluation sans spoiler (revealAnswers === false), on masque les marqueurs nominatifs
    if (!this.showGuidance || !this.revealAnswers || !this.annotations.length) {
      if (this.markersPlugin) {
        this.markersPlugin.setMarkers([]);
      }
      return;
    }

    const markers: SeriesMarker<Time>[] = this.annotations.map(ann => {
      const c = this.candles[ann.candleIndex] || this.candles[this.candles.length - 1];
      const isBreakout = ann.type === 'BREAKOUT';
      const isPullback = ann.type === 'PULLBACK';

      return {
        time: c.time as UTCTimestamp,
        position: isBreakout ? 'aboveBar' : isPullback ? 'belowBar' : 'aboveBar',
        color: ann.color,
        shape: isBreakout ? 'arrowUp' : isPullback ? 'circle' : 'arrowDown',
        text: ann.label
      };
    });

    if (!this.markersPlugin) {
      this.markersPlugin = createSeriesMarkers(this.candlestickSeries, markers);
    } else {
      this.markersPlugin.setMarkers(markers);
    }
  }

  private applyCoachHighlight(): void {
    if (!this.activeHighlight || !this.candlestickSeries) return;

    if (this.activeHighlight === 'RESISTANCE' && this.resistanceLine) {
      this.resistanceLine.applyOptions({ lineWidth: 2, lineStyle: LineStyle.Solid, color: '#fbbf24' });
      setTimeout(() => {
        this.resistanceLine?.applyOptions({ lineWidth: 1, lineStyle: LineStyle.Dashed, color: '#f59e0b' });
      }, 3500);
    }

    if (this.activeHighlight === 'SUPPORT' && this.supportLine) {
      this.supportLine.applyOptions({ lineWidth: 2, lineStyle: LineStyle.Solid, color: '#f4f6f8' });
      setTimeout(() => {
        this.supportLine?.applyOptions({ lineWidth: 1, lineStyle: LineStyle.Dashed, color: '#c7cbd1' });
      }, 3500);
    }

    if (this.activeHighlight === 'CURRENT_PRICE' && this.currentPriceLine) {
      this.currentPriceLine.applyOptions({ lineWidth: 2, color: '#34d399' });
      setTimeout(() => {
        this.currentPriceLine?.applyOptions({ lineWidth: 1, color: 'rgba(8, 153, 129, 0.55)' });
      }, 3500);
    }
  }

  private calculateEMA(candles: Candle[], period: number): { time: UTCTimestamp; value: number }[] {
    if (candles.length < 2) return [];
    const k = 2 / (period + 1);
    const result: { time: UTCTimestamp; value: number }[] = [];
    let ema = candles[0].close;
    result.push({ time: candles[0].time as UTCTimestamp, value: Number(ema.toFixed(this.precision)) });

    for (let i = 1; i < candles.length; i++) {
      ema = candles[i].close * k + ema * (1 - k);
      result.push({
        time: candles[i].time as UTCTimestamp,
        value: Number(ema.toFixed(this.precision))
      });
    }
    return result;
  }

  // Actions barre d'outils compacte
  setTimeframe(tf: Timeframe): void {
    if (this.selectedTimeframe === tf) return;
    this.selectedTimeframe = tf;
    this.refreshChartData();
    if (this.chart) {
      this.updateChartData();
    }
  }

  toggleIndicatorsMenu(): void {
    this.indicatorsMenuOpen = !this.indicatorsMenuOpen;
  }

  toggleAnalysisToolsMenu(): void {
    this.analysisToolsMenuOpen = !this.analysisToolsMenuOpen;
  }

  closeAnalysisToolsMenu(): void {
    this.analysisToolsMenuOpen = false;
  }

  get activeToolsCount(): number {
    let c = 0;
    if (this.showEma20) c++;
    if (this.showEma50) c++;
    if (this.showVolume) c++;
    if (this.showLevels) c++;
    if (this.showOhlc) c++;
    if (this.showGuidance) c++;
    return c;
  }

  toggleAllIndicators(): void {
    const anyOn = this.showEma20 || this.showEma50;
    this.showEma20 = !anyOn;
    this.showEma50 = !anyOn;
    this.updateChartData();
  }

  toggleEma20(): void {
    this.showEma20 = !this.showEma20;
    this.updateChartData();
  }

  toggleEma50(): void {
    this.showEma50 = !this.showEma50;
    this.updateChartData();
  }

  toggleVolume(): void {
    this.showVolume = !this.showVolume;
    this.updateChartData();
  }

  toggleLevels(): void {
    this.showLevels = !this.showLevels;
    this.updatePriceLines();
  }

  toggleOhlc(): void {
    this.showOhlc = !this.showOhlc;
  }

  toggleGuidance(): void {
    this.showGuidance = !this.showGuidance;
    this.updateMarkers();
  }

  openGlossary(termKey: string): void {
    const entry = FINANCIAL_GLOSSARY[termKey];
    if (!entry) return;
    this.activeGlossaryTerm = this.activeGlossaryTerm?.key === entry.key ? null : entry;
  }

  closeGlossary(): void {
    this.activeGlossaryTerm = null;
  }

  triggerCoach(): void {
    const latest = this.annotations[this.annotations.length - 1];
    const prompt = latest && this.revealAnswers
      ? `Explique la zone ${latest.label} sur ${this.asset} autour de ${this.currentPrice.toFixed(this.precision)}`
      : `Analyse la structure du prix et les niveaux clés sur ${this.asset} (${this.currentPrice.toFixed(this.precision)}) sans donner directement la réponse.`;
    this.askCoach.emit(prompt);
  }

  resetZoom(): void {
    this.chart?.timeScale().fitContent();
  }

  get hasActiveIndicators(): boolean {
    return this.showEma20 || this.showEma50;
  }

  get supportDisplayPrice(): string {
    const sup = this.levels.find(l => l.type === 'SUPPORT');
    return sup ? sup.price.toFixed(this.precision) : '—';
  }

  get resistanceDisplayPrice(): string {
    const res = this.levels.find(l => l.type === 'RESISTANCE');
    return res ? res.price.toFixed(this.precision) : '—';
  }

  get contextualGuidanceText(): string {
    const latest = this.annotations[this.annotations.length - 1];
    if (this.revealAnswers && latest) {
      return `${latest.label} — ${latest.subtext || ''}`;
    }
    if (latest?.hint) {
      return latest.hint;
    }
    if (this.chartContext === 'quiz') {
      return 'Analysez la longueur des mèches, la taille du corps et la proximité des seuils pour formuler votre hypothèse.';
    }
    if (this.chartContext === 'mission') {
      return 'Observez la progression des bougies autour des zones clés avant de valider votre réponse.';
    }
    return 'Survolez une bougie pour lire ses valeurs OHLC et vérifier la convergence entre prix, volume et niveaux clés.';
  }

  getCandleDelta(c: Candle): string {
    if (!c || c.open === 0) return '+0.00%';
    const pct = ((c.close - c.open) / c.open) * 100;
    return `${pct >= 0 ? '+' : ''}${pct.toFixed(2)}%`;
  }

  private prefersReducedMotion(): boolean {
    return typeof window !== 'undefined' &&
      window.matchMedia &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  }

  private stopProgressiveReveal(): void {
    if (this.revealTimer) {
      clearInterval(this.revealTimer);
      this.revealTimer = null;
    }
  }

  private startProgressiveReveal(): void {
    this.stopProgressiveReveal();
    if (!this.candlestickSeries || !this.chart || this.candles.length <= 10) return;

    const tailCount = Math.min(8, Math.floor(this.candles.length / 3));
    const baseCount = this.candles.length - tailCount;
    this.revealIndex = baseCount;

    const renderSlice = (count: number) => {
      const slice = this.candles.slice(0, count);
      this.candlestickSeries?.setData(
        slice.map(c => ({
          time: c.time as UTCTimestamp,
          open: c.open,
          high: c.high,
          low: c.low,
          close: c.close
        }))
      );
      if (this.volumeSeries) {
        this.volumeSeries.setData(
          this.showVolume
            ? slice.map(c => ({
                time: c.time as UTCTimestamp,
                value: c.volume,
                color: c.isBullish ? 'rgba(8, 153, 129, 0.34)' : 'rgba(242, 54, 69, 0.34)'
              }))
            : []
        );
      }
      if (this.ema20Series) {
        this.ema20Series.setData(this.showEma20 ? this.calculateEMA(slice, 14) : []);
      }
      if (this.ema50Series) {
        this.ema50Series.setData(this.showEma50 ? this.calculateEMA(slice, 25) : []);
      }
    };

    this.ngZone.runOutsideAngular(() => {
      renderSlice(this.revealIndex);
      this.updatePriceLines();
      this.chart?.timeScale().fitContent();

      this.revealTimer = setInterval(() => {
        if (this.revealPaused) return;
        this.revealIndex += 1;
        if (this.revealIndex >= this.candles.length) {
          renderSlice(this.candles.length);
          this.updateMarkers();
          this.stopProgressiveReveal();
          this.ngZone.run(() => this.revealComplete.emit());
          return;
        }
        renderSlice(this.revealIndex);
      }, 220);
    });
  }

  ngOnDestroy(): void {
    this.stopProgressiveReveal();
    if (this.resizeObserver) {
      this.resizeObserver.disconnect();
      this.resizeObserver = null;
    }
    if (this.chart) {
      this.chart.remove();
      this.chart = null;
    }
  }
}
