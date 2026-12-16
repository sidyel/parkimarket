import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideApi } from '../api';
import { provideI18n } from '../core/i18n/provide-i18n';
import { OwnerContext } from './owner-context';
import { OwnerSpace } from './owner-space';

const URL = '/api/v1/owner/parkings';
const REFERENTIALS = '/api/v1/public/referentials';

const parking = {
  id: 'p1',
  type: 'PARKING',
  name: 'Parc Fann',
  status: 'VALIDE',
  verified: true,
  ninea: '001',
  phone: '+221338000000',
  address: 'Rue 10',
  cityId: 'c1',
  acceptsDirectPayment: false,
  openingHours: [],
  services: [],
};

describe('Profil de l’établissement (F-PRO-02)', () => {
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

  it('prévient du retrait du badge et n’envoie que les jours renseignés', async () => {
    const http = TestBed.inject(HttpTestingController);
    void TestBed.inject(OwnerContext).load();
    const fixture = TestBed.createComponent(OwnerSpace);
    http.expectOne(`${REFERENTIALS}/cities`).flush([{ id: 'c1', name: 'Dakar' }]);
    http
      .expectOne('/api/v1/owner/workspace')
      .flush([{ id: 'p1', name: 'Parc Fann', status: 'VALIDE', owner: true }]);
    fixture.detectChanges();
    http.expectOne(`${URL}/p1`).flush(parking);
    fixture.detectChanges();
    http.expectOne(`${REFERENTIALS}/districts?parentId=c1`).flush([]);
    await fixture.whenStable();
    http.expectOne(`${URL}/p1/rental-policy`).flush({ minDriverAge: 21, minLicenseYears: 2 });
    const element = fixture.nativeElement as HTMLElement;
    const settle = async () => {
      fixture.detectChanges();
      await fixture.whenStable();
    };
    const fill = (selector: string, value: string) => {
      const input = element.querySelector<HTMLInputElement>(selector)!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
    };
    expect(element.textContent).not.toContain('retirera le badge');

    fill('[formcontrolname=ninea]', '999');
    fill('[aria-label="Lundi : ouverture"]', '08:00');
    fill('[aria-label="Lundi : fermeture"]', '19:00');
    await settle();
    expect(element.textContent).toContain('retirera le badge');

    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne(`${URL}/p1`);
    expect(request.request.body.information).toMatchObject({ type: 'PARKING', ninea: '999' });
    expect(request.request.body.openingHours).toEqual([
      { day: 1, closed: false, allDay: false, opensAt: '08:00', closesAt: '19:00' },
    ]);
    expect(request.request.body.services).toEqual([]);
  });

  it('applique « 24 h/24 » à tous les jours', async () => {
    const http = TestBed.inject(HttpTestingController);
    void TestBed.inject(OwnerContext).load();
    const fixture = TestBed.createComponent(OwnerSpace);
    http.expectOne(`${REFERENTIALS}/cities`).flush([{ id: 'c1', name: 'Dakar' }]);
    http
      .expectOne('/api/v1/owner/workspace')
      .flush([{ id: 'p1', name: 'Parc Fann', status: 'VALIDE', owner: true }]);
    fixture.detectChanges();
    http.expectOne(`${URL}/p1`).flush(parking);
    fixture.detectChanges();
    http.expectOne(`${REFERENTIALS}/districts?parentId=c1`).flush([]);
    await fixture.whenStable();
    http.expectOne(`${URL}/p1/rental-policy`).flush({ minDriverAge: 21, minLicenseYears: 2 });
    const element = fixture.nativeElement as HTMLElement;

    element.querySelector<HTMLInputElement>('[formcontrolname=allDay]')!.click();
    [...element.querySelectorAll('button')]
      .find((button) => button.textContent?.trim() === 'Appliquer à tous les jours')!
      .click();
    element.querySelector('form')!.dispatchEvent(new Event('submit'));

    const request = http.expectOne(`${URL}/p1`);
    expect(request.request.body.openingHours).toEqual(
      [1, 2, 3, 4, 5, 6, 7].map((day) => ({ day, closed: false, allDay: true })),
    );
  });
});
