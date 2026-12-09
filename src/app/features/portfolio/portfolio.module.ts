import { BuyScenarioComponent } from './components/buy-scenario/buy-scenario.component';
import { RiskComponent } from './pages/risk/risk.component';
import { VolatilityOutlookComponent } from './components/volatility-outlook/volatility-outlook.component';
import { OrderBookComponent } from './components/order-book/order-book.component';
import { OrdersComponent } from './pages/orders/orders.component';
import { NgModule } from '@angular/core';
import { SharedUiModule } from '../../shared/ui/shared-ui.module';
import { MarketDataModule } from '../market-data/market-data.module';

import { PortfolioOverviewComponent } from './pages/portfolio-overview/portfolio-overview.component';
import { PositionsComponent } from './pages/positions/positions.component';
import { ActivityComponent } from './pages/activity/activity.component';
import { AllocationComponent } from './pages/allocation/allocation.component';
import { PerformanceComponent } from './pages/performance/performance.component';
import { LeaderboardComponent } from './pages/leaderboard/leaderboard.component';
import { EquityCurveComponent } from './components/equity-curve/equity-curve.component';
import { TradeTicketComponent } from './components/trade-ticket/trade-ticket.component';
import { PositionDrawerComponent } from './components/position-drawer/position-drawer.component';
import { DashboardPortfolioStripComponent } from './components/dashboard-portfolio-strip/dashboard-portfolio-strip.component';
import { DashboardModulesRowComponent } from './components/dashboard-modules-row/dashboard-modules-row.component';
import { AdminPortfoliosComponent } from './components/admin-portfolios/admin-portfolios.component';

/** Portfolio: cash, trades, positions, activity, allocation, performance and the leaderboard. */
@NgModule({
  declarations: [
    BuyScenarioComponent, OrdersComponent,
    PortfolioOverviewComponent, PositionsComponent, ActivityComponent, AllocationComponent, PerformanceComponent, LeaderboardComponent,
    TradeTicketComponent, PositionDrawerComponent, EquityCurveComponent, DashboardPortfolioStripComponent, DashboardModulesRowComponent, AdminPortfoliosComponent,
    RiskComponent
  ],
  imports: [SharedUiModule, MarketDataModule, VolatilityOutlookComponent, OrderBookComponent],
  // Embedded in the old dashboard / admin pages (declared in AppModule).
  exports: [TradeTicketComponent, DashboardPortfolioStripComponent, DashboardModulesRowComponent, AdminPortfoliosComponent]
})
export class PortfolioModule {}
