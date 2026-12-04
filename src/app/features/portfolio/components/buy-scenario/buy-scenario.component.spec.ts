import { HttpClient } from '@angular/common/http';
import { Subject, firstValueFrom, timer } from 'rxjs';
import { BuyScenarioComponent } from './buy-scenario.component';

describe('Buy scenario interaction', () => {
  it('discards superseded responses and only submits valid estimates', async () => {
    const first = new Subject<unknown>();
    const next = new Subject<unknown>();
    const post = jasmine.createSpy('post').and.returnValues(first, next);
    const component = new BuyScenarioComponent({post} as unknown as HttpClient);
    try {
      component.reference = 20;
      component.quantity = 10;
      component.toggle();
      await firstValueFrom(timer(175));
      expect(post.calls.first().args[1]).toEqual({entry:20,target:22,stop:19,quantity:10});
      component.target = 24;
      component.calculate();
      first.next({data:{breakEven:123}});
      expect(component.result).toBeNull();
      await firstValueFrom(timer(175));
      next.next({data:{breakEven:20.161}});
      expect(component.result?.breakEven).toBe(20.161);
      component.stop = 21;
      component.calculate();
      expect(component.result).toBeNull();
      expect(component.message).toContain('stop at or below entry');
      expect(post).toHaveBeenCalledTimes(2);
      expect(post.calls.allArgs().every(args => args[0].endsWith('/scenarios/buy'))).toBeTrue();
    } finally {
      component.ngOnDestroy();
    }
  });
});
