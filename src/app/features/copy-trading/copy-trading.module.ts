import { NgModule } from '@angular/core';
import { RouterModule } from '@angular/router';
import { SharedUiModule } from '../../shared/ui/shared-ui.module';
import { CopyTradingComponent } from './pages/copy-trading/copy-trading.component';

/** Copy trading: offers, subscriptions, fee transparency and the master earnings dashboard. */
@NgModule({
  declarations: [CopyTradingComponent],
  imports: [SharedUiModule, RouterModule.forChild([{ path: '', component: CopyTradingComponent }])]
})
export class CopyTradingModule {}
