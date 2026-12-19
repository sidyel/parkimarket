import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { ReservationInspections } from './reservation-inspections';

const inspection = (signed: boolean) => ({
  id: 'i1',
  type: 'DEPART',
  mileage: 45200,
  fuelLevel: 6,
  notes: 'Rien à signaler',
  damages: ['Rayure aile gauche'],
  performedAt: '2026-12-19T09:00:00Z',
  signedAt: signed ? '2026-12-19T10:00:00Z' : undefined,
  signUntil: '2026-12-20T09:00:00Z',
  signable: !signed,
  photos: [{ src: '/media/a.jpg', srcset: '/media/a.jpg 400w' }],
  clientPhotos: [],
});

@Component({
  imports: [ReservationInspections],
  template: '<pm-reservation-inspections reservationId="r1" />',
})
class Host {}

describe('État des lieux vu par le client (F-CLI-28)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [provideI18n(), provideHttpClient(), provideHttpClientTesting(), provideApi('')],
    }),
  );

  it('montre le constat « Non signé », puis la signature avec la case et le code reçu par SMS', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    http.expectOne('/api/v1/me/reservations/r1/inspections').flush([inspection(false)]);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('[data-unsigned]')).not.toBeNull();
    expect(element.textContent).toContain('45200 km');
    expect(element.textContent).toContain('Rayure aile gauche');
    expect(element.querySelectorAll('img').length).toBe(1);
    expect(element.querySelector('[data-code]')).toBeNull();

    element.querySelector<HTMLButtonElement>('[data-ask-code]')!.click();
    const ask = http.expectOne('/api/v1/me/reservations/r1/sign-inspection/code');
    expect(ask.request.body).toEqual({ type: 'DEPART' });
    ask.flush(null);
    fixture.detectChanges();

    const submit = element.querySelector<HTMLButtonElement>('[data-sign-submit]')!;
    expect(submit.disabled).toBe(true);
    element.querySelector<HTMLInputElement>('[data-accepted]')!.click();
    const code = element.querySelector<HTMLInputElement>('[data-code]')!;
    code.value = '123456';
    code.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(submit.disabled).toBe(false);
    element.querySelector<HTMLFormElement>('[data-sign]')!.dispatchEvent(new Event('submit'));

    const sign = http.expectOne('/api/v1/me/reservations/r1/sign-inspection');
    expect(sign.request.body).toEqual({ type: 'DEPART', accepted: true, code: '123456' });
    sign.flush([inspection(true)]);
    fixture.detectChanges();
    expect(element.querySelector('[data-signed]')).not.toBeNull();
    expect(element.querySelector('[data-unsigned]')).toBeNull();
  });

  it('envoie le commentaire de désaccord avec la signature, et montre la version du client', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    http.expectOne('/api/v1/me/reservations/r1/inspections').flush([inspection(false)]);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    element.querySelector<HTMLButtonElement>('[data-ask-code]')!.click();
    http.expectOne('/api/v1/me/reservations/r1/sign-inspection/code').flush(null);
    fixture.detectChanges();
    element.querySelector<HTMLInputElement>('[data-accepted]')!.click();
    const code = element.querySelector<HTMLInputElement>('[data-code]')!;
    code.value = '123456';
    code.dispatchEvent(new Event('input'));
    const comment = element.querySelector<HTMLTextAreaElement>('[data-comment]')!;
    comment.value = 'Rayure non notée';
    comment.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    element.querySelector<HTMLFormElement>('[data-sign]')!.dispatchEvent(new Event('submit'));
    const sign = http.expectOne('/api/v1/me/reservations/r1/sign-inspection');
    expect(sign.request.body.comment).toBe('Rayure non notée');
    sign.flush([
      {
        ...inspection(true),
        clientComment: 'Rayure non notée',
        clientPhotos: [{ src: '/media/c.jpg', srcset: '/media/c.jpg 400w' }],
      },
    ]);
    fixture.detectChanges();
    expect(element.querySelector('[data-client-side]')?.textContent).toContain('Rayure non notée');
  });
});
