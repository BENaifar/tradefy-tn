import { HttpClient } from '@angular/common/http';
import { firstValueFrom, of, throwError, timer } from 'rxjs';
import { OrdersComponent } from './orders.component';

describe('Trading desk refresh', () => {
  const order = {id:'one',ticker:'TJARI',side:'BUY',type:'LIMIT',status:'PENDING',quantity:30,
    remainingQuantity:30,filledQuantity:0,timeInForce:'DAY',createdAt:'',averagePrice:null,totalFees:0,
    limitPrice:1,stopPrice:null,takeProfitPrice:null};
  function desk(http: object) {
    return new OrdersComponent(http as HttpClient, jasmine.createSpyObj('Auth',['isAdmin']),
      jasmine.createSpyObj('Portfolio',['refresh']), jasmine.createSpyObj('Ticket',['open']));
  }
  it('loads current status and pages fills independently of timeline events', async () => {
    const current = {...order,status:'FILLED',remainingQuantity:0,filledQuantity:30};
    const c = desk({get(url:string, options?:{params:{page:number}}) {
      if (url.endsWith('/executions')) {
        const start = (options?.params.page ?? 0)*25;
        return of({data:{content:Array.from({length:Math.min(25,30-start)},(_,i)=>({id:String(start+i)})),totalElements:30}});
      }
      if (url.endsWith('/timeline')) return of({data:{content:[{id:1}],totalElements:1}});
      return of({data:current});
    }});
    c.details(order);
    await firstValueFrom(timer(0));
    expect(c.selected?.status).toBe('FILLED');
    expect(c.fills.length).toBe(25);
    c.moreHistory('fills');
    await firstValueFrom(timer(0));
    expect(c.fills.length).toBe(30);
    expect(c.eventPages).toBe(1);
  });
  it('retains the confirmed cancellation when refresh fails and retries only reads', async () => {
    const post = jasmine.createSpy().and.returnValue(of({data:{...order,status:'CANCELLED'}}));
    const c = desk({post,get:()=>throwError(()=>new Error('offline'))});
    c.orders=[order];
    c.cancel(order);
    await firstValueFrom(timer(0));
    expect(c.orders[0].status).toBe('CANCELLED');
    expect(c.error).toContain('Order update saved');
    c.refresh();
    await firstValueFrom(timer(0));
    expect(post).toHaveBeenCalledTimes(1);
    expect(c.portfolio.refresh).toHaveBeenCalledTimes(2);
  });
});
