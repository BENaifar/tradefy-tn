import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { LandingComponent } from './features/landing/landing.component';
import { LoginComponent } from './features/user/login/login.component';
import { RegisterComponent } from './features/user/register/register.component';
import { ForgotPasswordComponent } from './features/user/forgot-password/forgot-password.component';
import { ResetPasswordComponent } from './features/user/reset-password/reset-password.component';
import { ProfileComponent } from './features/user/profile/profile.component';
import { AuthGuard } from './core/guards/auth.guard';
import { AdminGuard } from './core/guards/admin.guard';
import { AdminDashboardComponent } from './features/admin/admin-dashboard/admin-dashboard.component';
import { LearningComponent } from './features/learning/learning.component';
// MARKET-PORTFOLIO: start
import { MarketsComponent } from './features/market-data/pages/markets/markets.component';
import { InstrumentComponent } from './features/market-data/pages/instrument/instrument.component';
import { ChartComponent } from './features/market-data/pages/chart/chart.component';
import { WatchlistComponent } from './features/market-data/pages/watchlist/watchlist.component';
import { OrdersComponent } from './features/portfolio/pages/orders/orders.component';
import { PortfolioOverviewComponent } from './features/portfolio/pages/portfolio-overview/portfolio-overview.component';
import { PositionsComponent } from './features/portfolio/pages/positions/positions.component';
import { ActivityComponent } from './features/portfolio/pages/activity/activity.component';
import { AllocationComponent } from './features/portfolio/pages/allocation/allocation.component';
import { PerformanceComponent } from './features/portfolio/pages/performance/performance.component';
import { LeaderboardComponent } from './features/portfolio/pages/leaderboard/leaderboard.component';
import { RiskComponent } from './features/portfolio/pages/risk/risk.component';
// MARKET-PORTFOLIO: end

const routes: Routes = [
  { path: '', component: LandingComponent },
  { path: 'login', component: LoginComponent },
  { path: 'register', component: RegisterComponent },
  { path: 'forgot-password', component: ForgotPasswordComponent },
  { path: 'reset-password', component: ResetPasswordComponent },
  {
    path: 'dashboard',
    component: ProfileComponent,
    canActivate: [AuthGuard],
    // ACTUARIAL: lazy-loaded Actuarial module rendered inside the dashboard workspace
    children: [
      {
        path: 'actuarial',
        loadChildren: () => import('./features/actuarial/actuarial.module').then((m) => m.ActuarialModule)
      }
    ]
  },
  { path: 'actuarial', redirectTo: 'dashboard/actuarial', pathMatch: 'prefix' },
  { path: 'learning', component: LearningComponent, canActivate: [AuthGuard] },
  { path: 'academy', redirectTo: 'learning', pathMatch: 'full' },
  { path: 'admin', component: AdminDashboardComponent, canActivate: [AuthGuard, AdminGuard] },
  { path: 'profile', redirectTo: 'dashboard', pathMatch: 'full' },
  // MARKET-PORTFOLIO: start
  { path: 'markets', component: MarketsComponent, canActivate: [AuthGuard] },
  { path: 'markets/:ticker', component: InstrumentComponent, canActivate: [AuthGuard] },
  { path: 'chart', component: ChartComponent, canActivate: [AuthGuard] },
  { path: 'chart/:ticker', component: ChartComponent, canActivate: [AuthGuard] },
  { path: 'watchlist', component: WatchlistComponent, canActivate: [AuthGuard] },
  { path: 'trading', redirectTo: 'portfolio/orders', pathMatch: 'full' },
  { path: 'portfolio', component: PortfolioOverviewComponent, canActivate: [AuthGuard] },
  { path: 'portfolio/orders', component: OrdersComponent, canActivate: [AuthGuard] },
  { path: 'portfolio/positions', component: PositionsComponent, canActivate: [AuthGuard] },
  { path: 'portfolio/activity', component: ActivityComponent, canActivate: [AuthGuard] },
  { path: 'portfolio/allocation', component: AllocationComponent, canActivate: [AuthGuard] },
  { path: 'portfolio/performance', component: PerformanceComponent, canActivate: [AuthGuard] },
  { path: 'portfolio/risk', component: RiskComponent, canActivate: [AuthGuard] },
  {
    path: 'strategy',
    canActivate: [AuthGuard],
    loadChildren: () => import('./features/strategy/strategy.module').then((m) => m.StrategyModule)
  },
  {
    path: 'copy-trading',
    canActivate: [AuthGuard],
    loadChildren: () => import('./features/copy-trading/copy-trading.module').then((m) => m.CopyTradingModule)
  },
  { path: 'leaderboard', component: LeaderboardComponent, canActivate: [AuthGuard] },
  // MARKET-PORTFOLIO: end
  { path: '**', redirectTo: '' }
];

@NgModule({
  imports: [RouterModule.forRoot(routes, {
    scrollPositionRestoration: 'top',
    anchorScrolling: 'enabled'
  })],
  exports: [RouterModule]
})
export class AppRoutingModule { }
