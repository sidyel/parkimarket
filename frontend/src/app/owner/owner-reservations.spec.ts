import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideApi } from '../api';
import { provideI18n } from '../core/i18n/provide-i18n';
import { OwnerContext } from './owner-context';
import { OwnerReservations } from './owner-reservations';

const row = (id: string, status: string, paymentMode = 'EN_LIGNE') => ({
  id,
  reference: `PM-${id}`,
  status,
  listingId: 'l1',
  listingTitle: 'Toyota Corolla',
  clientName: 'Awa Ndiaye',
  start: '2027-01-20T08:00:00Z',
  end: '2027-01-23T08:00:00Z',
  paymentMode,
  totalAmount: 75000,
  onlineAmount: paymentMode === 'EN_LIGNE' ? 75000 : 0,
});

describe('Réservations de l’établissement (F-PRO-30 à F-PRO-34)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
      ],
    }),
  );

  it('ne propose que les actions qui ont un sens pour chaque statut', () => {
    const http = TestBed.inject(HttpTestingController);
    TestBed.inject(OwnerContext).selectedId.set('p1');
    const fixture = TestBed.createComponent(OwnerReservations);
    fixture.detectChanges();
    http
      .expectOne('/api/v1/owner/parkings/p1/reservations')
      .flush([
        row('1', 'EN_ATTENTE_CONFIRMATION'),
        row('2', 'CONFIRMEE', 'ESPECES'),
        row('3', 'EN_COURS'),
        row('4', 'TERMINEE'),
      ]);
    fixture.detectChanges();
    const items = [...(fixture.nativeElement as HTMLElement).querySelectorAll('.resv__item')];
    const buttons = (index: number) =>
      [...items[index].querySelectorAll('.resv__actions button')].map((button) =>
        button.textContent?.trim(),
      );
    expect(buttons(0)).toEqual(['Accepter', 'Refuser']);
    expect(buttons(1)).toEqual([
      'Paiement reçu',
      'Véhicule remis',
      'Client non présenté',
      'Annuler',
    ]);
    expect(buttons(2)).toEqual(['Véhicule rendu']);
    expect(buttons(3)).toEqual([]);
  });

  it('propose encore « Paiement reçu » sur une location terminée non encaissée (8.5)', () => {
    const http = TestBed.inject(HttpTestingController);
    TestBed.inject(OwnerContext).selectedId.set('p1');
    const fixture = TestBed.createComponent(OwnerReservations);
    fixture.detectChanges();
    http
      .expectOne('/api/v1/owner/parkings/p1/reservations')
      .flush([{ ...row('1', 'TERMINEE', 'ESPECES'), cashAwaited: true }]);
    fixture.detectChanges();
    const buttons = [
      ...(fixture.nativeElement as HTMLElement).querySelectorAll('.resv__actions button'),
    ].map((button) => button.textContent?.trim());
    expect(buttons).toEqual(['Paiement reçu']);
  });

  it('explique le refus de remise quand l’identité n’est pas validée (RG-14)', () => {
    const http = TestBed.inject(HttpTestingController);
    TestBed.inject(OwnerContext).selectedId.set('p1');
    const fixture = TestBed.createComponent(OwnerReservations);
    fixture.detectChanges();
    http.expectOne('/api/v1/owner/parkings/p1/reservations').flush([row('2', 'CONFIRMEE')]);
    fixture.detectChanges();
    const handover = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')].find(
      (button) => button.textContent?.includes('Véhicule remis'),
    )!;
    handover.click();
    http
      .expectOne('/api/v1/owner/reservations/2/handover')
      .flush({ code: 'IDENTITY_NOT_VERIFIED' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      'identité du client n’est pas encore validée',
    );
  });
});
