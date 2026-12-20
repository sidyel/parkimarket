import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { OwnerContext } from './owner-context';
import { OwnerSpots } from './owner-spots';
import { signal } from '@angular/core';

/** F-PRO-52 : le plan d'occupation se rafraîchit toutes les 30 secondes. */
describe('OwnerSpots', () => {
  afterEach(() => vi.useRealTimers());

  it('affiche les places par état et recharge le plan toutes les 30 secondes', async () => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideTranslateService(),
        { provide: OwnerContext, useValue: { selectedId: signal('p1') } },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(OwnerSpots);
    fixture.detectChanges();
    const cell = (state: string) => [
      { id: 's1', number: 'A1', zoneName: 'Principale', type: 'COUVERTE', size: 'VOITURE', state },
    ];
    http.expectOne('http://localhost:8080/api/v1/owner/parkings/p1/occupancy').flush(cell('LIBRE'));
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('[data-spot]')?.getAttribute('data-state')).toBe('LIBRE');

    vi.advanceTimersByTime(30_000);
    http
      .expectOne('http://localhost:8080/api/v1/owner/parkings/p1/occupancy')
      .flush(cell('OCCUPEE'));
    fixture.detectChanges();
    expect(root.querySelector('[data-spot]')?.getAttribute('data-state')).toBe('OCCUPEE');
    http.verify();
  });
});
