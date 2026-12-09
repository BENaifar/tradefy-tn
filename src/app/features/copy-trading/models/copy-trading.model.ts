export type OfferStatus = 'PENDING' | 'EXECUTED' | 'REJECTED' | 'EXPIRED' | 'FAILED';
export type CopySide = 'BUY' | 'SELL';
export type CommissionStatus = 'PENDING' | 'SETTLED' | 'VOIDED';

export interface MasterTraderSummary {
  userId: number;
  displayName: string;
  performanceFeeRate: number;
  followers: number;
  following: boolean;
  me: boolean;
}

export interface SubscriptionResponse {
  id: number;
  masterUserId: number;
  masterName: string;
  performanceFeeRate: number;
  copyBudget: number;
  maxPerTradeAmount: number;
  committedAmount: number;
  active: boolean;
  createdAt: string;
  closedAt: string | null;
}

export interface CopyOffer {
  id: number;
  masterUserId: number;
  masterName: string;
  ticker: string;
  side: CopySide;
  masterQuantity: number;
  masterPrice: number;
  suggestedQuantity: number;
  status: OfferStatus;
  createdAt: string;
  expiresAt: string;
  secondsRemaining: number;
  decidedAt: string | null;
  executedQuantity: number | null;
  executedPrice: number | null;
  executionId: string | null;
  note: string | null;
  realizedPnl: number | null;
  commission: number | null;
}

export interface CopyCommissionRow {
  id: number;
  followerUserId: number;
  masterUserId: number;
  masterName: string;
  ticker: string;
  quantity: number;
  realizedProfit: number;
  billableProfit: number;
  rate: number;
  amount: number;
  status: CommissionStatus;
  highWaterMarkBefore: number;
  highWaterMarkAfter: number;
  note: string | null;
  createdAt: string;
  settledAt: string | null;
}

export interface FollowerFeeSummary {
  masterUserId: number;
  masterName: string;
  performanceFeeRate: number;
  cumulativeRealizedProfit: number;
  highWaterMark: number;
  billableNow: number;
  totalCharged: number;
  pendingAmount: number;
  commissions: CopyCommissionRow[];
}

export interface FollowerEarningsRow {
  followerUserId: number;
  followerName: string;
  cumulativeRealizedProfit: number;
  highWaterMark: number;
  totalCharged: number;
  pendingAmount: number;
  lastCommissionAt: string | null;
}

export interface MasterProfile {
  userId: number;
  displayName: string;
  enabled: boolean;
  performanceFeeRate: number;
  minPerformanceFeeRate: number;
  maxPerformanceFeeRate: number;
  earningsBalance: number;
  followers: number;
  commissionsPaid: number;
}

export interface MasterEarnings {
  masterUserId: number;
  displayName: string;
  enabled: boolean;
  performanceFeeRate: number;
  earningsBalance: number;
  totalCharged: number;
  settledCount: number;
  pendingCount: number;
  activeFollowers: number;
  followers: FollowerEarningsRow[];
  recent: CopyCommissionRow[];
}

export interface CreateSubscriptionRequest {
  masterUserId: number;
  copyBudget: number;
  maxPerTradeAmount: number;
}

export interface UpdateSubscriptionRequest {
  copyBudget: number;
  maxPerTradeAmount: number;
}

export interface UpdateMasterProfileRequest {
  enabled: boolean;
  performanceFeeRate: number;
}

/** Payload pushed on /topic/copy/{userId}; it only announces an offer, the list is reloaded over REST. */
export interface CopyOfferEvent {
  offerId: number;
  followerUserId: number;
  masterUserId: number;
  ticker: string;
  side: CopySide;
  proposedQuantity: number;
  masterPrice: number;
  expiresAt: string;
}

export interface CopyApiError {
  kind: string;
  status: number;
  message: string;
  path: string;
}
