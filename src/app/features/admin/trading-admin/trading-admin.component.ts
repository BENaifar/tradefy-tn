import { Component, Input, OnDestroy, OnInit } from '@angular/core';
import { SharedUiModule } from '../../../shared/ui/shared-ui.module';
import { ConfirmService } from '../../../shared/ui/util/confirm.service';
import { Section } from '../../../shared/ui/util/section';
import { ToastService } from '../../../shared/ui/util/toast.service';
import { AdminOrderPage, AdminTradingOrder, AdminTradingService, TradingSimulationStatus } from '../services/admin-trading.service';

/**
 * Trading Desk supervision inside the admin console. Uses only the existing Trading API:
 * execution engine status, pause / resume of virtual execution, and the list of all simulated orders.
 */
@Component({
  selector: 'app-trading-admin',
  standalone: true,
  imports: [SharedUiModule],
  templateUrl: './trading-admin.component.html',
  styleUrls: ['./trading-admin.component.scss']
})
export class TradingAdminComponent implements OnInit, OnDestroy {
  /** userId -> display name, from the user list the admin console already loads. */
  @Input() userNames: Record<number, string> = {};

  readonly pageSize = 25;
  page = 0;
  busy = false;
  status: Section<TradingSimulationStatus>;
  orders: Section<AdminOrderPage>;

  constructor(private api: AdminTradingService, private confirm: ConfirmService, private toast: ToastService) {
    this.status = new Section<TradingSimulationStatus>(toast);
    this.orders = new Section<AdminOrderPage>(toast);
  }

  ngOnInit(): void {
    this.status.load(() => this.api.status());
    this.loadOrders(0);
  }

  ngOnDestroy(): void { this.status.destroy(); this.orders.destroy(); }

  loadOrders(page: number): void {
    this.page = Math.max(0, page);
    this.orders.load(() => this.api.orders(this.page, this.pageSize), true);
  }

  refresh(): void { this.status.reload(); this.loadOrders(this.page); }

  toggleExecution(): void {
    const s = this.status.data;
    if (!s || this.busy) return;
    const pause = !s.paused;
    this.confirm.confirm({
      title: pause ? 'Pause virtual execution?' : 'Resume virtual execution?',
      message: pause
        ? 'While paused, simulated market orders are cancelled and limit / protection orders stay pending without being filled. The change is recorded in the order audit trail.'
        : 'Pending limit and protection orders can be filled again, and market orders execute normally.',
      confirmLabel: pause ? 'Pause execution' : 'Resume execution',
      danger: pause
    }).subscribe(ok => {
      if (!ok) return;
      this.busy = true;
      this.api.setPaused(pause).subscribe({
        next: st => { this.busy = false; this.status.data = st; this.toast.success(pause ? 'Execution paused' : 'Execution resumed'); },
        error: e => { this.busy = false; this.toast.reportError({ kind: '', message: e.message }); }
      });
    });
  }

  userLabel(id: number | null | undefined): string {
    if (id === null || id === undefined) return '—';
    return this.userNames[id] ?? `User #${id}`;
  }

  statusClass(o: AdminTradingOrder): string {
    switch (o.status) {
      case 'FILLED': return 'pos';
      case 'REJECTED': case 'EXPIRED': return 'neg';
      case 'CANCELLED': return '';
      default: return 'warn';
    }
  }

  label(v: string | null | undefined): string { return (v ?? '').replace(/_/g, ' '); }

  trackOrder(_: number, o: AdminTradingOrder): string { return o.id; }
}
