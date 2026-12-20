import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { ReservationDisputes } from './reservation-disputes';

const dispute = (extra: object = {}) => ({
  id: 'd1',
  openedBy: 'PARKING',
  status: 'OUVERT',
  reason: 'Retard important',
  description: 'Le véhicule n’est pas rendu',
  openedAt: '2026-12-18T10:00:00Z',
  debtAmount: 0,
  commissionCredit: 0,
  clientFiles: [],
  parkingFiles: [],
  ...extra,
});

@Component({
  imports: [ReservationDisputes],
  template: '<pm-reservation-disputes reservationId="r1" [canOpen]="true" />',
})
class Host {}

@Component({
  imports: [ReservationDisputes],
  template: '<pm-reservation-disputes reservationId="r1" [staff]="true" [canOpen]="true" />',
})
class StaffHost {}

describe('Litige d’une location (F-CLI-54)', () => {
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

  it('le client ouvre un litige : motif et description obligatoires', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    http.expectOne('/api/v1/me/reservations/r1/disputes').flush([]);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    element.querySelector<HTMLButtonElement>('[data-open-dispute]')!.click();
    fixture.detectChanges();
    expect(element.querySelector<HTMLButtonElement>('[data-submit-dispute]')!.disabled).toBe(true);

    await fixture.whenStable();
    const reason = element.querySelector<HTMLInputElement>('input[name=reason]')!;
    reason.value = 'Rayure';
    reason.dispatchEvent(new Event('input'));
    const description = element.querySelector<HTMLTextAreaElement>('textarea[name=description]')!;
    description.value = 'Rayure sur la portière';
    description.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    element
      .querySelector<HTMLFormElement>('[data-dispute-form]')!
      .dispatchEvent(new Event('submit'));
    const request = http.expectOne((r) => r.url.startsWith('/api/v1/me/reservations/r1/disputes'));
    expect(request.request.method).toBe('POST');
    expect(request.request.params.get('reason')).toBe('Rayure');
    request.flush(dispute({ openedBy: 'CLIENT', reason: 'Rayure' }));
    fixture.detectChanges();
    expect(element.querySelector('[data-dispute]')).not.toBeNull();
    // Un litige ouvert : plus de bouton pour en ouvrir un second.
    expect(element.querySelector('[data-open-dispute]')).toBeNull();
  });

  it('l’autre partie donne sa version, une seule fois', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    http.expectOne('/api/v1/me/reservations/r1/disputes').flush([dispute()]);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
    const answer = element.querySelector<HTMLTextAreaElement>('textarea[name=answer]')!;
    answer.value = 'Je rends le véhicule demain';
    answer.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();
    element
      .querySelector<HTMLFormElement>('[data-dispute-respond]')!
      .dispatchEvent(new Event('submit'));
    const request = http.expectOne((r) =>
      r.url.startsWith('/api/v1/me/reservations/r1/disputes/response'),
    );
    request.flush(dispute({ response: 'Je rends le véhicule demain' }));
    fixture.detectChanges();
    expect(element.querySelector('[data-dispute-response]')).not.toBeNull();
    expect(element.querySelector('[data-dispute-respond]')).toBeNull();
  });

  it('l’établissement voit la décision et la dette déduite du prochain règlement', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(StaffHost);
    fixture.detectChanges();
    http.expectOne('/api/v1/owner/reservations/r1/disputes').flush([
      dispute({
        openedBy: 'CLIENT',
        status: 'TRANCHE',
        decision: 'REMBOURSEMENT_PARTIEL',
        decisionAmount: 10000,
        decisionNote: 'Réparation',
        debtAmount: 9000,
        commissionCredit: 1000,
      }),
    ]);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('[data-dispute-decision]')!.textContent).toContain('partie');
    expect(element.querySelector('[data-dispute-debt]')).not.toBeNull();
    expect(element.querySelector('[data-dispute-credit]')).not.toBeNull();
    expect(element.querySelector('[data-open-dispute]')).not.toBeNull();
  });
});
