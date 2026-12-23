import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideApi } from '../../../api';
import { provideI18n } from '../../../core/i18n/provide-i18n';
import { AdminAlerts } from './alerts';

const ALERTS = '/api/v1/admin/alerts';
const alert = (type: string) => ({
  id: 'a1',
  type,
  entityType: 'PURCHASE',
  entityId: 'p1',
  detail: 'Remise contestée',
  createdAt: '2026-12-18T10:00:00Z',
  links: [],
});

describe('Alertes : décision sur un achat contesté (13.2)', () => {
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

  it('propose libérer ou rembourser, avec un montant facultatif, et envoie le motif', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminAlerts);
    http
      .expectOne((r) => r.url === ALERTS)
      .flush({ content: [alert('PURCHASE_DISPUTED')], totalElements: 1 });
    await fixture.whenStable();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    (element.querySelector('.alerts__item button') as HTMLButtonElement).click();
    fixture.detectChanges();
    const choices = Array.from(element.querySelectorAll<HTMLInputElement>('input[type=radio]'));
    expect(choices.map((c) => c.value)).toEqual(['LIBERER', 'REMBOURSER']);
    expect(element.querySelector('input[type=number]')).toBeNull();

    choices[1].click();
    fixture.detectChanges();
    const amount = element.querySelector<HTMLInputElement>('input[type=number]')!;
    amount.value = '200000';
    amount.dispatchEvent(new Event('input'));
    const note = element.querySelector<HTMLTextAreaElement>('textarea')!;
    note.value = 'Le client a raison';
    note.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    element.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));

    const request = http.expectOne(`${ALERTS}/a1/handle`);
    expect(request.request.body).toEqual({
      note: 'Le client a raison',
      decision: 'REMBOURSER',
      amount: 200000,
    });
  });

  it('absence contestée : confirmer ou annuler l’absence, sans montant, avec le motif (8.4)', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminAlerts);
    http
      .expectOne((r) => r.url === ALERTS)
      .flush({
        content: [{ ...alert('RENTAL_NO_SHOW_CONTESTED'), entityType: 'RESERVATION' }],
        totalElements: 1,
      });
    await fixture.whenStable();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    (element.querySelector('.alerts__item button') as HTMLButtonElement).click();
    fixture.detectChanges();
    const choices = Array.from(element.querySelectorAll<HTMLInputElement>('input[type=radio]'));
    expect(choices.map((c) => c.value)).toEqual(['ABSENCE_CONFIRMEE', 'ABSENCE_ANNULEE']);
    expect(element.querySelector('input[type=number]')).toBeNull();
    choices[1].click();
    fixture.detectChanges();
    const note = element.querySelector<HTMLTextAreaElement>('textarea')!;
    note.value = 'Le client était sur place';
    note.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    element.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne(`${ALERTS}/a1/handle`);
    expect(request.request.body).toEqual({
      note: 'Le client était sur place',
      decision: 'ABSENCE_ANNULEE',
    });
    request.flush({});
  });

  it('location restée confirmée : elle a eu lieu ou non, sans montant, avec le motif (9.6)', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminAlerts);
    http
      .expectOne((r) => r.url === ALERTS)
      .flush({
        content: [{ ...alert('RENTAL_UNFINISHED'), entityType: 'RESERVATION' }],
        totalElements: 1,
      });
    await fixture.whenStable();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    (element.querySelector('.alerts__item button') as HTMLButtonElement).click();
    fixture.detectChanges();
    const choices = Array.from(element.querySelectorAll<HTMLInputElement>('input[type=radio]'));
    expect(choices.map((c) => c.value)).toEqual(['LOCATION_TENUE', 'LOCATION_NON_TENUE']);
    expect(element.querySelector('input[type=number]')).toBeNull();
    choices[0].click();
    fixture.detectChanges();
    const note = element.querySelector<HTMLTextAreaElement>('textarea')!;
    note.value = 'Le client a rendu le véhicule';
    note.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    element.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne(`${ALERTS}/a1/handle`);
    expect(request.request.body).toEqual({
      note: 'Le client a rendu le véhicule',
      decision: 'LOCATION_TENUE',
    });
    request.flush({});
  });

  it('litige de location : quatre décisions, un montant obligatoire pour une retenue ou un remboursement partiel (F-ADM-40)', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminAlerts);
    http
      .expectOne((r) => r.url === ALERTS)
      .flush({
        content: [{ ...alert('RENTAL_DISPUTE'), entityType: 'RESERVATION', entityId: 'r9' }],
        totalElements: 1,
      });
    await fixture.whenStable();
    fixture.detectChanges();
    // Le dossier (versions, états des lieux, conversation) se charge avec l'alerte.
    http.expectOne('/api/v1/admin/reservations/r9/dispute-file').flush({
      disputes: [],
      inspections: [],
      returnFees: [],
    });
    http.expectOne('/api/v1/admin/reservations/r9/conversation').flush(null);
    const element = fixture.nativeElement as HTMLElement;

    (element.querySelector('.alerts__item > .alerts__actions button') as HTMLButtonElement).click();
    fixture.detectChanges();
    const choices = Array.from(element.querySelectorAll<HTMLInputElement>('input[type=radio]'));
    expect(choices.map((c) => c.value)).toEqual([
      'REMBOURSEMENT_TOTAL',
      'REMBOURSEMENT_PARTIEL',
      'RETENUE_CAUTION',
      'REJET',
    ]);
    choices[1].click();
    fixture.detectChanges();
    const note = element.querySelector<HTMLTextAreaElement>('textarea')!;
    note.value = 'Réparation de la portière';
    note.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    // Sans montant, le bouton reste fermé.
    expect(element.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(true);
    const amount = element.querySelector<HTMLInputElement>('input[type=number]')!;
    amount.value = '10000';
    amount.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    element.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne(`${ALERTS}/a1/handle`);
    expect(request.request.body).toEqual({
      note: 'Réparation de la portière',
      decision: 'REMBOURSEMENT_PARTIEL',
      amount: 10000,
    });
  });
});
