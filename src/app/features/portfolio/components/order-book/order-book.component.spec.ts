import { HttpClient } from '@angular/common/http';
import { firstValueFrom, of, throwError, timer } from 'rxjs';
import { OrderBookComponent } from './order-book.component';

describe('Order book', () => {
  it('puts the best ask next to the spread and reports failures', async () => {
    const book = { ticker: 'AETEC', last: 10, bids: [{ price: 9.9, quantity: 5, mine: 0 }],
      asks: [{ price: 10.1, quantity: 10, mine: 0 }, { price: 10.2, quantity: 20, mine: 0 }] };
    const get = jasmine.createSpy('get').and.returnValues(of({ data: book }), throwError(() => new Error('offline')));
    const component = new OrderBookComponent({ get } as unknown as HttpClient);
    try {
      component.ticker = 'AETEC';
      component.ngOnChanges();
      await firstValueFrom(timer(20));
      expect(component.asks.map(l => l.price)).toEqual([10.2, 10.1]);
      expect(component.spread).toBeCloseTo(0.2, 6);
      expect(component.width(component.asks[0])).toBe(100);
      component.ngOnChanges();
      await firstValueFrom(timer(20));
      expect(component.book).toBeNull();
      expect(component.failed).toBeTrue();
    } finally {
      component.ngOnDestroy();
    }
  });
});
