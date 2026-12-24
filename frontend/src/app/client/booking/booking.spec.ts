import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, provideRouter } from '@angular/router';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { Booking } from './booking';

const listing = {
  id: 'l1',
  type: 'LOCATION',
  title: 'Toyota Corolla 2020 à Dakar',
  path: '/vehicule/toyota-corolla-abc123',
  rental: {
    pricePerDay: 25000,
    minDays: 1,
    maxDays: 30,
    options: [],
    seasons: [],
    chauffeurPricePerDay: 10000,
  },
};

const quote = {
  days: 3,
  pricePerDay: 25000,
  rentalAmount: 75000,
  seasonDays: 0,
  discountAmount: 0,
  chauffeurAmount: 0,
  optionsAmount: 0,
  totalAmount: 75000,
  deposit: 100000,
  modes: [
    { mode: 'EN_LIGNE', serviceFee: 0, onlineAmount: 75000, depositPercent: 0 },
    { mode: 'MIXTE', serviceFee: 0, onlineAmount: 15000, depositPercent: 20 },
  ],
};

describe('Réservation en trois écrans (F-CLI-20 à F-CLI-23)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: new Map([['code', 'abc123']]) } },
        },
      ],
    }),
  );

  it('montre le prix exact et les modes ouverts, puis réserve avec le mode choisi', async () => {
    const http = TestBed.inject(HttpTestingController);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(Booking);
    http.expectOne('/api/v1/public/listings/code/abc123').flush(listing);
    fixture.detectChanges();
    http
      .expectOne((request) => request.url === '/api/v1/public/listings/l1/availability')
      .flush({ unavailable: [] });

    const page = fixture.componentInstance as unknown as {
      start: { set(value: string): void };
      end: { set(value: string): void };
      showSummary(): void;
      reserve(): void;
      mode: { set(value: string): void };
    };
    page.start.set('2027-01-20T08:00');
    page.end.set('2027-01-23T08:00');
    page.showSummary();
    const preview = http.expectOne('/api/v1/me/reservations/quote');
    expect(preview.request.body).toMatchObject({ listingId: 'l1', withChauffeur: false });
    preview.flush(quote);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Total à payer');
    expect(text).toContain('Paiement sécurisé');
    expect(text).toContain('Acompte de');
    // Un seul bouton terracotta par écran (UX-02).
    expect(fixture.nativeElement.querySelectorAll('.pm-btn--accent').length).toBe(1);

    page.mode.set('MIXTE');
    page.reserve();
    const created = http.expectOne('/api/v1/me/reservations');
    expect(created.request.body).toMatchObject({ paymentMode: 'MIXTE' });
    created.flush({ id: 'r1' });
    expect(navigate).toHaveBeenCalledWith(['/mes-reservations', 'r1']);
  });

  it('affiche la phrase du code d’erreur quand les dates sont prises', () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Booking);
    http.expectOne('/api/v1/public/listings/code/abc123').flush(listing);
    fixture.detectChanges();
    http
      .expectOne((request) => request.url === '/api/v1/public/listings/l1/availability')
      .flush({ unavailable: [] });
    const page = fixture.componentInstance as unknown as {
      start: { set(value: string): void };
      end: { set(value: string): void };
      showSummary(): void;
    };
    page.start.set('2027-01-20T08:00');
    page.end.set('2027-01-23T08:00');
    page.showSummary();
    http
      .expectOne('/api/v1/me/reservations/quote')
      .flush({ code: 'RESERVATION_OVERLAP' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('n’est plus libre');
    http.verify();
  });
});
