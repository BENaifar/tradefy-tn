import { NgModule } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { HttpClientModule, HTTP_INTERCEPTORS } from '@angular/common/http';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';

import { AppRoutingModule } from './app-routing.module';
import { AppComponent } from './app.component';

// Core Interceptors
import { JwtInterceptor } from './core/interceptors/jwt.interceptor';

// Shared Components
import { NavbarComponent } from './shared/components/navbar/navbar.component';
import { FooterComponent } from './shared/components/footer/footer.component';
import { TradingChartComponent } from './shared/components/trading-chart/trading-chart.component';

// Features
import { LandingComponent } from './features/landing/landing.component';
import { LoginComponent } from './features/user/login/login.component';
import { RegisterComponent } from './features/user/register/register.component';
import { ForgotPasswordComponent } from './features/user/forgot-password/forgot-password.component';
import { ResetPasswordComponent } from './features/user/reset-password/reset-password.component';
import { ProfileComponent } from './features/user/profile/profile.component';
import { AdminDashboardComponent } from './features/admin/admin-dashboard/admin-dashboard.component';
import { LearningComponent } from './features/learning/learning.component';
import { TradingRoomLobbyComponent } from './features/learning/coop/trading-room-lobby/trading-room-lobby.component';
import { TradingRoomGameComponent } from './features/learning/coop/trading-room-game/trading-room-game.component';
import { VisualQuizActivityComponent } from './features/learning/coop/visual-quiz-activity/visual-quiz-activity.component';
import { TradeDecisionReplayComponent } from './features/learning/coop/trade-decision-replay/trade-decision-replay.component';
import { CourseMissionInteractiveComponent } from './features/learning/course-mission-interactive/course-mission-interactive.component';
import { MiniLessonsInteractiveComponent } from './features/learning/coop/mini-lessons-interactive/mini-lessons-interactive.component';
// MARKET-PORTFOLIO: start
import { SharedUiModule } from './shared/ui/shared-ui.module';
import { MarketDataModule } from './features/market-data/market-data.module';
import { PortfolioModule } from './features/portfolio/portfolio.module';
import { TradingAdminComponent } from './features/admin/trading-admin/trading-admin.component';
import { AdminMetricsComponent } from './features/actuarial/admin/admin-metrics.component';
import { ProductAdminComponent } from './features/actuarial/admin/product-admin.component';
// MARKET-PORTFOLIO: end

@NgModule({
  declarations: [
    AppComponent,
    NavbarComponent,
    FooterComponent,
    LandingComponent,
    LoginComponent,
    RegisterComponent,
    ForgotPasswordComponent,
    ResetPasswordComponent,
    ProfileComponent,
    AdminDashboardComponent,
    LearningComponent
  ],
  imports: [
    BrowserModule,
    AppRoutingModule,
    HttpClientModule,
    FormsModule,
    ReactiveFormsModule,
    TradingChartComponent,
    TradingRoomLobbyComponent,
    TradingRoomGameComponent,
    VisualQuizActivityComponent,
    TradeDecisionReplayComponent,
    MiniLessonsInteractiveComponent,
    CourseMissionInteractiveComponent,
    // MARKET-PORTFOLIO: start
    SharedUiModule,
    MarketDataModule,
    PortfolioModule,
    // MARKET-PORTFOLIO: end
    // Unified back-office: Trading Desk and Actuarial admin sections
    TradingAdminComponent,
    AdminMetricsComponent,
    ProductAdminComponent
  ],
  providers: [
    { provide: HTTP_INTERCEPTORS, useClass: JwtInterceptor, multi: true }
  ],
  bootstrap: [AppComponent]
})
export class AppModule { }
