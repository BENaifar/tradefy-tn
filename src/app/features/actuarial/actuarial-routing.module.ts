import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { AdminGuard } from '../../core/guards/admin.guard';
import { ProductAdminComponent } from './admin/product-admin.component';
import { HistoryComponent } from './history/history.component';
import { InsurancePortfolioComponent } from './insurance-portfolio/insurance-portfolio.component';
import { ModelsComparisonComponent } from './models-comparison/models-comparison.component';
import { ReserveComponent } from './reserve/reserve.component';
import { ReservesInvestmentComponent } from './reserves-investment/reserves-investment.component';
import { RiskDeskComponent } from './risk-desk/risk-desk.component';
import { ActuarialShellComponent } from './shell/actuarial-shell.component';
import { SituationComponent } from './situation/situation.component';
import { StressTestComponent } from './stress-test/stress-test.component';
import { PremiumSimulatorComponent } from './simulator/premium-simulator.component';

const routes: Routes = [
  {
    path: '',
    component: ActuarialShellComponent,
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'simulateur' },
      { path: 'simulateur', component: PremiumSimulatorComponent },
      { path: 'provisionnement', component: ReserveComponent },
      { path: 'portefeuille', component: InsurancePortfolioComponent },
      { path: 'risk-desk', component: RiskDeskComponent },
      { path: 'reserves', component: ReservesInvestmentComponent },
      { path: 'stress', component: StressTestComponent },
      { path: 'synthese', component: SituationComponent },
      { path: 'modeles', component: ModelsComparisonComponent },
      { path: 'historique', component: HistoryComponent },
      { path: 'admin', component: ProductAdminComponent, canActivate: [AdminGuard] },
    ],
  },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ActuarialRoutingModule {}
