export interface ChartDataset {
  label: string;
  data: number[];
  backgroundColor?: string | string[];
  borderColor?: string | string[];
  borderWidth?: number;
  fill?: boolean;
  tension?: number;
}

export interface ChartConfig {
  type: 'line' | 'bar' | 'pie' | 'doughnut';
  title: string;
  labels: string[];
  datasets: ChartDataset[];
}

export interface VoiceCopilotResponse {
  spokenResponse: string;
  displayText: string;
  hasChart: boolean;
  chartConfig?: ChartConfig;
  detectedIntent?: string;
  sentiment?: string;
  fallbackUsed?: boolean;
  aiMode?: string;
}

export interface HighlightStep {
  target: 'RESISTANCE' | 'SUPPORT' | 'BREAKOUT' | 'PULLBACK' | 'CURRENT_PRICE' | 'REJECTION' | string;
  label: string;
  durationMs: number;
}

export interface SimulatorCoachRequest {
  action: 'BRIEFING' | 'EXPLAIN_CHART' | 'ASK' | 'DECISION_FEEDBACK';
  asset: string;
  currentPrice: number;
  stepIndex: number;
  totalSteps: number;
  situation: string;
  userQuestion?: string;
  scenarioCode?: string;
  playerRole?: string;
  competitionMode?: boolean;
  capital?: number;
  initialCapital?: number;
  riskScore?: number;
  pnl?: number;
  learnerDecision?: string;
  decisionOutcome?: string;
  chartSummary?: string;
}

export interface SimulatorCoachResponse {
  spoken_response: string;
  display_text: string;
  action: string;
  highlight_sequence?: HighlightStep[];
  is_demo_mode: boolean;
  fallback_used?: boolean;
  ai_mode?: string;
}