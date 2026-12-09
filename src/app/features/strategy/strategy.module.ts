import { NgModule } from '@angular/core';
import { RouterModule } from '@angular/router';
import { SharedUiModule } from '../../shared/ui/shared-ui.module';
import { StrategyLabComponent } from './pages/strategy-lab/strategy-lab.component';

/** Strategy research: catalog, signals, backtests and the comparison dashboard. Read-only. */
@NgModule({
  declarations: [StrategyLabComponent],
  imports: [SharedUiModule, RouterModule.forChild([{ path: '', component: StrategyLabComponent }])]
})
export class StrategyModule {}
