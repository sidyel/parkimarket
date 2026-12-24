import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { OwnerContext } from './owner-context';
import { OwnerStatsPage } from './owner-stats';

const URL = 'http://localhost:8080/api/v1/owner/parkings/p1/stats';

const stats = (withRevenue: boolean) => ({
  from: '2026-12-01',
  to: '2026-12-31',
  rentals: 3,
  cancellations: 1,
  cancellationPercent: 25,
  reviewCount: 2,
  averageRating: 4.5,
  ...(withRevenue ? { revenue: 145000, revenueAfterCommission: 134000 } : {}),
  vehicles: [
    {
      vehicleId: 'v1',
      label: 'Toyota Hiace',
      plate: 'DK1111AB',
      rentals: 2,
      cancellations: 0,
      ...(withRevenue ? { revenue: 75000 } : {}),
    },
  ],
  totalViews: 12,
  listings: [{ listingId: 'l1', title: 'Hiace à Dakar', type: 'LOCATION', views: 12 }],
  viewsPerDay: [
    { day: '2026-12-03', views: 4 },
    { day: '2026-12-04', views: 8 },
  ],
});

/** F-PRO-65 : les statistiques, sans revenu pour un gestionnaire. */
describe('OwnerStatsPage', () => {
  function render() {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideTranslateService(),
        { provide: OwnerContext, useValue: { selectedId: signal('p1') } },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(OwnerStatsPage);
    fixture.detectChanges();
    return { fixture, http, root: fixture.nativeElement as HTMLElement };
  }

  it('montre les revenus, les véhicules les plus loués et les vues par jour', async () => {
    const { fixture, http, root } = render();
    http.expectOne((request) => request.url === URL).flush(stats(true));
    fixture.detectChanges();

    expect(root.querySelector('[data-stat="revenue"]')).not.toBeNull();
    expect(root.querySelector('[data-stat="cancellation"]')?.textContent).toContain('25');
    expect(root.querySelector('[data-top-vehicles]')?.textContent).toContain('Toyota Hiace');
    expect(root.querySelector('[data-vehicle-revenue]')).not.toBeNull();
    expect(root.querySelectorAll('[data-views-per-day] li').length).toBe(2);
    // La barre du jour le plus vu occupe toute la largeur, l'autre la moitié.
    const bars = root.querySelectorAll<HTMLElement>('.stats__bar');
    expect(bars[1].style.width).toBe('100%');
    expect(bars[0].style.width).toBe('50%');
    http.verify();
  });

  it('un gestionnaire ne voit aucun revenu (le serveur ne les envoie pas)', () => {
    const { fixture, http, root } = render();
    http.expectOne((request) => request.url === URL).flush(stats(false));
    fixture.detectChanges();

    expect(root.querySelector('[data-stat="revenue"]')).toBeNull();
    expect(root.querySelector('[data-vehicle-revenue]')).toBeNull();
    expect(root.querySelector('[data-stat="rentals"]')).not.toBeNull();
  });

  it('relit les chiffres pour la période choisie', async () => {
    const { fixture, http, root } = render();
    http.expectOne((request) => request.url === URL).flush(stats(true));
    fixture.detectChanges();

    await fixture.whenStable();
    const from = root.querySelector<HTMLInputElement>('[data-stats-from]')!;
    from.value = '2026-12-10';
    from.dispatchEvent(new Event('input'));
    (root.querySelector('[data-stats-apply]') as HTMLButtonElement).click();

    const next = http.expectOne((request) => request.url === URL);
    expect(next.request.params.get('from')).toBe('2026-12-10');
    expect(next.request.params.get('to')).toBe('2026-12-31');
    next.flush(stats(true));
  });
});
