import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { ComparePage } from './compare-page';

const API = 'http://localhost:8080/api/v1/public/listings/compare';

const fiche = (id: string, price: number) => ({
  id,
  type: 'LOCATION',
  title: `Toyota ${id}`,
  path: `/vehicule/toyota-${id}`,
  rental: { pricePerDay: price, minDays: 1, maxDays: 30, options: [], seasons: [] },
  photos: [],
  vehicle: {
    brandName: 'Toyota',
    modelName: 'Hiace',
    fuel: 'DIESEL',
    seats: 9,
    equipments: [],
    documentsVerified: true,
  },
  parking: { name: 'Auto Dakar', cityName: 'Dakar', verified: true },
});

function open(stored: unknown[]) {
  localStorage.setItem('pm.compare', JSON.stringify(stored));
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([]),
      provideTranslateService(),
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(ComparePage);
  fixture.detectChanges();
  http.match(`${API}/limit`).forEach((request) => request.flush({ max: 3 }));
  return { http, fixture };
}

/** F-CLI-18 : les véhicules choisis côte à côte. */
describe('ComparePage', () => {
  afterEach(() => localStorage.clear());

  it('montre un véhicule par colonne, dans l’ordre choisi, avec les prix', () => {
    const { http, fixture } = open([
      { id: 'a', type: 'LOCATION', title: 'A' },
      { id: 'b', type: 'LOCATION', title: 'B' },
    ]);
    const request = http.expectOne((r) => r.url === API);
    expect(request.request.params.getAll('ids')).toEqual(['a', 'b']);
    request.flush([fiche('a', 45000), fiche('b', 50000)]);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelectorAll('[data-compare-column]').length).toBe(2);
    expect(root.textContent).toContain('Toyota a');
    expect(root.textContent).toContain('45');
    expect(root.querySelector('.compare__scroll')).not.toBeNull();
  });

  it('retirer une colonne la retire aussi de la sélection', () => {
    const { http, fixture } = open([
      { id: 'a', type: 'LOCATION', title: 'A' },
      { id: 'b', type: 'LOCATION', title: 'B' },
    ]);
    http.expectOne((r) => r.url === API).flush([fiche('a', 45000), fiche('b', 50000)]);
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('[data-compare-drop]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('[data-compare-column]').length).toBe(1);
    expect(
      JSON.parse(localStorage.getItem('pm.compare') ?? '[]').map((e: { id: string }) => e.id),
    ).toEqual(['b']);
  });

  it('une annonce retirée entre-temps disparaît de la sélection', () => {
    const { http, fixture } = open([
      { id: 'a', type: 'LOCATION', title: 'A' },
      { id: 'gone', type: 'LOCATION', title: 'Gone' },
    ]);
    http.expectOne((r) => r.url === API).flush([fiche('a', 45000)]);
    fixture.detectChanges();
    expect(
      JSON.parse(localStorage.getItem('pm.compare') ?? '[]').map((e: { id: string }) => e.id),
    ).toEqual(['a']);
  });

  it('sans sélection : un message et aucune requête', () => {
    const { http, fixture } = open([]);
    http.expectNone((r) => r.url === API);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-compare-empty]')).not.toBeNull();
  });
});
