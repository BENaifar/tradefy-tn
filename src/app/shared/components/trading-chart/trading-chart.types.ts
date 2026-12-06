export interface Candle {
  index: number;
  time: number; // Unix timestamp en secondes pour TradingView Lightweight Charts
  timeStr: string;
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number;
  isBullish: boolean;
  annotation?: string;
}

export interface ChartLevel {
  id: string;
  type: 'SUPPORT' | 'RESISTANCE' | 'CURRENT_PRICE' | 'STOP_LOSS' | 'TARGET' | 'CUSTOM';
  price: number;
  label: string;
  shortLabel?: string;
  color: string;
  dashed?: boolean;
}

export interface PedagogicalAnnotation {
  candleIndex: number;
  label: string;
  subtext?: string;
  hint?: string;
  type: 'BREAKOUT' | 'PULLBACK' | 'REVERSAL' | 'REJECTION' | 'RANGE';
  color: string;
}

export type Timeframe = '1m' | '5m' | '15m' | '1h';

export type ChartContext =
  | 'course'
  | 'mission'
  | 'simulator'
  | 'exercise'
  | 'arena'
  | 'coop'
  | 'quiz'
  | 'debrief';

export type PedagogicalLevel = 'essential' | 'analysis' | 'pro';

export interface FinancialTermGlossary {
  key: string;
  label: string;
  summary: string;
  interpretation: string;
}