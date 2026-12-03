import { CommonModule } from '@angular/common';
import { NgModule } from '@angular/core';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { ActuarialRoutingModule } from './actuarial-routing.module';
import { ProductAdminComponent } from './admin/product-admin.component';
import { HistoryComponent } from './history/history.component';
import { InsurancePortfolioComponent } from './insurance-portfolio/insurance-portfolio.component';
import { ModelsComparisonComponent } from './models-comparison/models-comparison.component';
import { ReserveComponent } from './reserve/reserve.component';
import { ReservesInvestmentComponent } from './reserves-investment/reserves-investment.component';
import { RiskDeskComponent } from './risk-desk/risk-desk.component';
import { SituationComponent } from './situation/situation.component';
import { StressTestComponent } from './stress-test/stress-test.component';
import { FrNumberPipe } from './shared/fr-number.pipe';
import { ActuarialShellComponent } from './shell/actuarial-shell.component';
import { PremiumSimulatorComponent } from './simulator/premium-simulator.component';
import { ShapExplanationComponent } from './simulator/shap-explanation.component';

@NgModule({
  declarations: [
    ActuarialShellComponent,
    PremiumSimulatorComponent,
    ShapExplanationComponent,
    InsurancePortfolioComponent,
    RiskDeskComponent,
    ReservesInvestmentComponent,
    StressTestComponent,
    SituationComponent,
    ReserveComponent,
    ModelsComparisonComponent,
    HistoryComponent,
    FrNumberPipe,
  ],
  imports: [CommonModule, FormsModule, ReactiveFormsModule, ActuarialRoutingModule,ProductAdminComponent],
})
export class ActuarialModule {}
