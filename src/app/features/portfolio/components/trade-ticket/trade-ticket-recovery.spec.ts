import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { EMPTY, of, throwError } from 'rxjs';
import { AuthService } from '../../../../core/services/auth.service';
import { TradeTicketService } from '../../../../shared/ui/util/trade-ticket.service';
import { QuoteStore } from '../../../market-data/services/quote.store';
import { PortfolioStore } from '../../services/portfolio.store';
import { TradeTicketComponent } from './trade-ticket.component';

describe('Trade ticket confirmation recovery', () => {
  it('resends the exact order and key after losing the response and recreating the ticket', () => {
    const slot = 'tradefy.pending-order.900001';
    localStorage.removeItem(slot);
    const state = new TradeTicketService();
    const submissions: {key: string; body: unknown}[] = [];
    const http = {
      post(url: string, body: unknown, options?: {headers: Record<string, string>}) {
        if (url.endsWith('/preview')) return of({data: {allowed: true}});
        submissions.push({key: options!.headers['Idempotency-Key'], body});
        if (submissions.length === 1) return throwError(() => new HttpErrorResponse({status: 0}));
        return of({data: {id: 'original', status: 'FILLED', ticker: 'TJARI'}});
      }
    };
    const create = () => new TradeTicketComponent(state,
      {has: () => true, quote$: () => EMPTY} as unknown as QuoteStore,
      {vm$: EMPTY, refresh: () => {}, ensureLoaded: () => {}} as unknown as PortfolioStore,
      http as unknown as HttpClient, jasmine.createSpyObj('Toast', ['reportError']),
      jasmine.createSpyObj('Router', ['navigate']), {currentUserValue: {id: 900001}} as AuthService);
    let ticket = create();
    try {
      ticket.ngOnInit();
      state.open({ticker: 'TJARI', quantity: 3});
      ticket.review();
      ticket.confirm();
      expect(ticket.step).toBe('recover');
      ticket.close();
      ticket.ngOnDestroy();
      ticket = create();
      ticket.ngOnInit();
      state.open({ticker: 'OTHER', quantity: 10});
      expect(ticket.step).toBe('recover');
      ticket.confirm();
      expect(submissions.length).toBe(2);
      expect(submissions[0].key).toBeTruthy();
      expect(submissions[1]).toEqual(submissions[0]);
      expect(ticket.result?.id).toBe('original');
      expect(localStorage.getItem(slot)).toBeNull();
    } finally {
      ticket.ngOnDestroy();
      localStorage.removeItem(slot);
    }
  });
});
