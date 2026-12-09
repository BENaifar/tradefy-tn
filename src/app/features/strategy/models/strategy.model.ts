import { CandleInterval } from '../../market-data/models/market-data.model';

// Strategy module: its own API types. Field names come from tn.esprit.pi5eme.dto.strategy.

export interface StrategyApiError {
  kind: string;
  status: number;
  message: string;
  fieldErrors: Record<string, string>;
  path: string;
}

export type SignalKind = 'BUY' | 'SELL' | 'HOLD';
export type RiskLevel = 'LOW' | 'MODERATE' | 'HIGH' | 'UNKNOWN';

export interface StrategyParam {
  name: string; label: string; defaultValue: number; min: number; max: number; integer: boolean; description: string;
}

export interface StrategyDefinition {
  code: string; name: string; category: string; description: string; rule: string;
  params: StrategyParam[]; riskNotes: string[];
}

export interface SignalPoint {
  /** Epoch seconds. */
  time: number;
  close: number;
  signal: SignalKind;
  values: Record<string, number | null>;
}

export interface StrategySignalResponse {
  strategy: string; strategyName: string; ticker: string; interval: CandleInterval;
  from: string; to: string; params: Record<string, number>; asOf: string;
  latestSignal: SignalKind | null; latestPrice: number | null; rule: string;
  points: SignalPoint[]; dataSources: string[]; syntheticData: boolean; candlesUsed: number;
  insufficientData: boolean; message: string | null; disclaimer: string;
}

export interface EquityPoint { time: number; equity: number; close: number; }

export interface StrategyTrade {
  entryTime: number; exitTime: number; entryPrice: number; exitPrice: number; quantity: number;
  pnl: number; pnlPct: number; barsHeld: number; exitReason: 'SIGNAL' | 'OPEN_AT_END';
}

export interface BacktestResponse {
  strategy: string; strategyName: string; ticker: string; interval: CandleInterval;
  from: string; to: string; params: Record<string, number>;
  initialCapital: number; finalEquity: number;
  totalReturnPct: number | null; benchmarkReturnPct: number | null; annualizedReturnPct: number | null;
  volatilityPct: number | null; sharpe: number | null; sortino: number | null;
  maxDrawdownPct: number | null; calmar: number | null; winRatePct: number | null;
  profitFactor: number | null; trades: number; closedTrades: number; winTrades: number; lossTrades: number;
  avgWinPct: number | null; avgLossPct: number | null; expectancyPct: number | null;
  exposurePct: number | null; var95Pct: number | null;
  riskLevel: RiskLevel; riskNotes: string[]; openPosition: boolean;
  equityCurve: EquityPoint[]; tradeLog: StrategyTrade[];
  dataSources: string[]; syntheticData: boolean; candlesUsed: number;
  insufficientData: boolean; message: string | null; disclaimer: string;
}

export interface StrategyComparisonRow {
  ticker: string; totalReturnPct: number | null; benchmarkReturnPct: number | null;
  annualizedReturnPct: number | null; sharpe: number | null; sortino: number | null;
  volatilityPct: number | null; maxDrawdownPct: number | null; winRatePct: number | null;
  trades: number; exposurePct: number | null; syntheticData: boolean; message: string | null;
}

export interface StrategyComparisonEntry {
  strategy: string; strategyName: string; tickersTested: number;
  avgReturnPct: number | null; avgBenchmarkReturnPct: number | null; avgExcessReturnPct: number | null;
  medianReturnPct: number | null; avgSharpe: number | null; avgMaxDrawdownPct: number | null;
  avgWinRatePct: number | null; totalTrades: number; bestTicker: string | null; worstTicker: string | null;
  rows: StrategyComparisonRow[];
}

export interface StrategyComparisonResponse {
  from: string; to: string; interval: CandleInterval; initialCapital: number;
  tickers: string[]; strategies: StrategyComparisonEntry[]; disclaimer: string;
}

export interface CompareRequest {
  strategies: string[];
  tickers: string[];
  interval: CandleInterval;
  from: string;
  to: string;
  initialCapital: number;
  paramsByStrategy?: Record<string, Record<string, string>>;
}

export interface StrategyQuery {
  ticker: string;
  interval: CandleInterval;
  from: string;
  to: string;
  initialCapital?: number;
  params?: Record<string, number>;
}
