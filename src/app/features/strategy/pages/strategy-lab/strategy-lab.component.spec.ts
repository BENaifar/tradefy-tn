import { of } from 'rxjs';
import { ToastService } from '../../../../shared/ui/util/toast.service';
import { WatchlistService } from '../../../market-data/services/watchlist.service';
import {
  BacktestResponse, StrategyComparisonResponse, StrategyDefinition, StrategySignalResponse
} from '../../models/strategy.model';
import { StrategyService } from '../../services/strategy.service';
import { StrategyLabComponent } from './strategy-lab.component';

describe('StrategyLabComponent', () => {
  const definition: StrategyDefinition = {
    code: 'SMA_CROSSOVER', name: 'Moving Average Crossover', category: 'Trend following',
    description: '', rule: 'BUY on a cross up.', riskNotes: ['Whipsaws.'],
    params: [
      { name: 'fast', label: 'Fast period', defaultValue: 20, min: 2, max: 200, integer: true, description: '' },
      { name: 'slow', label: 'Slow period', defaultValue: 50, min: 3, max: 500, integer: true, description: '' }
    ]
  };

  const backtest = {
    strategy: 'SMA_CROSSOVER', strategyName: 'Moving Average Crossover', ticker: 'TJARI', interval: 'D1',
    from: '2025-01-01', to: '2026-01-01', params: { fast: 20, slow: 50 },
    initialCapital: 100000, finalEquity: 112500,
    totalReturnPct: 12.5, benchmarkReturnPct: 8, annualizedReturnPct: 12.5, volatilityPct: 18,
    sharpe: 0.7, sortino: 0.9, maxDrawdownPct: 14.2, calmar: 0.88, winRatePct: 55,
    profitFactor: 1.4, trades: 2, closedTrades: 2, winTrades: 1, lossTrades: 1,
    avgWinPct: 18, avgLossPct: -6, expectancyPct: 6, exposurePct: 60, var95Pct: 2.1,
    riskLevel: 'MODERATE', riskNotes: ['Two closed trades only.'], openPosition: false,
    equityCurve: [
      { time: 1, equity: 100000, close: 10 },
      { time: 2, equity: 105000, close: 11 },
      { time: 3, equity: 112500, close: 12 }
    ],
    tradeLog: [
      { entryTime: 1, exitTime: 2, entryPrice: 10, exitPrice: 11, quantity: 100, pnl: 100, pnlPct: 10, barsHeld: 1, exitReason: 'SIGNAL' }
    ],
    dataSources: ['BVMT'], syntheticData: false, candlesUsed: 3,
    insufficientData: false, message: null, disclaimer: 'Simulated.'
  } as unknown as BacktestResponse;

  const signals = {
    strategy: 'SMA_CROSSOVER', strategyName: 'Moving Average Crossover', ticker: 'TJARI', interval: 'D1',
    from: '2025-01-01', to: '2026-01-01', params: { fast: 20, slow: 50 }, asOf: '2026-01-01T10:00:00Z',
    latestSignal: 'BUY', latestPrice: 12, rule: '', points: [
      { time: 1, close: 10, signal: 'HOLD', values: {} },
      { time: 2, close: 11, signal: 'BUY', values: {} },
      { time: 3, close: 12, signal: 'SELL', values: {} }
    ],
    dataSources: ['BVMT'], syntheticData: false, candlesUsed: 3,
    insufficientData: false, message: null, disclaimer: ''
  } as unknown as StrategySignalResponse;

  const comparison = {
    from: '2025-01-01', to: '2026-01-01', interval: 'D1', initialCapital: 100000,
    tickers: ['AB', 'TJARI', 'SFBT'], disclaimer: 'Simulated.', strategies: [
      {
        strategy: 'SMA_CROSSOVER', strategyName: 'Moving Average Crossover', tickersTested: 3,
        avgReturnPct: 4, avgBenchmarkReturnPct: 8, avgExcessReturnPct: -4, medianReturnPct: 3,
        avgSharpe: 0.4, avgMaxDrawdownPct: 12, avgWinRatePct: 50, totalTrades: 12,
        bestTicker: 'SFBT', worstTicker: 'AB', rows: []
      }
    ]
  } as StrategyComparisonResponse;

  let api: jasmine.SpyObj<StrategyService>;
  let component: StrategyLabComponent;

  beforeEach(() => {
    api = jasmine.createSpyObj<StrategyService>('StrategyService',
      ['catalog', 'signals', 'backtest', 'compare', 'resetCatalog']);
    api.catalog.and.returnValue(of([definition]));
    api.backtest.and.returnValue(of(backtest));
    api.signals.and.returnValue(of(signals));
    api.compare.and.returnValue(of(comparison));
    const watchlist = { list: () => of([{ ticker: 'AB' }, { ticker: 'TJARI' }, { ticker: 'SFBT' }]) } as unknown as WatchlistService;
    const toast = { success: () => undefined, error: () => undefined, reportError: () => undefined } as unknown as ToastService;
    component = new StrategyLabComponent(api, watchlist, toast);
    component.ngOnInit();
  });

  it('selects the first strategy with its default parameters and runs it', () => {
    expect(component.code).toBe('SMA_CROSSOVER');
    expect(component.params['fast']).toBe(20);
    expect(component.params['slow']).toBe(50);
    expect(api.backtest).toHaveBeenCalled();
    expect(component.backtest?.totalReturnPct).toBe(12.5);
  });

  it('shows a dash for the average of a side with no trade', () => {
    expect(component.pctOrDash(null)).toBe('—');
    expect(component.pctOrDash(undefined)).toBe('—');
    expect(component.pctOrDash(-6.35)).toBe('-6.35 %');
    expect(component.pctOrDash(20)).toBe('20 %');
  });

  it('draws the equity and benchmark lines from the response', () => {
    expect(component.equityPolyline.split(' ').length).toBe(3);
    expect(component.benchmarkPolyline.split(' ').length).toBe(3);
    expect(component.pricePolyline.split(' ').length).toBe(3);
  });

  it('places the buy and sell markers on the price line', () => {
    expect(component.signalMarkers.length).toBe(2);
    expect(component.signalMarkers[0].kind).toBe('BUY');
  });

  it('compares over the current and watchlist tickers without duplicates', () => {
    // The watchlist loaded after the first run and replaced the untouched default ticker.
    expect(component.comparisonTickers()).toEqual(['AB', 'TJARI', 'SFBT']);
  });

  it('keeps the parameter of the selected strategy when comparing', () => {
    component.setParam('fast', '10');
    component.compareAll();
    const body = api.compare.calls.mostRecent().args[0];
    expect(body.paramsByStrategy!['SMA_CROSSOVER']['fast']).toBe('10');
    expect(body.tickers.length).toBe(3);
    expect(body.strategies).toEqual(['SMA_CROSSOVER']);
    expect(component.comparison?.strategies[0].avgExcessReturnPct).toBe(-4);
    expect(component.comparing).toBeFalse();
  });

  it('shows the new strategy definition when another one is selected', () => {
    const other: StrategyDefinition = {
      ...definition, code: 'BREAKOUT', name: 'Breakout', params: [
        { name: 'entry', label: 'Entry', defaultValue: 20, min: 2, max: 200, integer: true, description: '' }
      ]
    };
    api.catalog.and.returnValue(of([definition, other]));
    component.catalog.reload();
    component.select('BREAKOUT');
    expect(component.definition?.code).toBe('BREAKOUT');
    expect(component.params['entry']).toBe(20);
  });
});
