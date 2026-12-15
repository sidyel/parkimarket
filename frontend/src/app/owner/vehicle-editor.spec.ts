import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideApi } from '../api';
import { provideI18n } from '../core/i18n/provide-i18n';
import { OwnerContext } from './owner-context';
import { VehicleEditor } from './vehicle-editor';

const REFERENTIALS = '/api/v1/public/referentials';

describe('Saisie d’un véhicule (F-PRO-10, RG-03)', () => {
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

  it('exige le châssis sans immatriculation et laisse le reste facultatif', async () => {
    const http = TestBed.inject(HttpTestingController);
    TestBed.inject(OwnerContext).selectedId.set('p1');
    const fixture = TestBed.createComponent(VehicleEditor);
    http.expectOne(`${REFERENTIALS}/brands`).flush([]);
    http.expectOne(`${REFERENTIALS}/categories`).flush([]);
    http.expectOne(`${REFERENTIALS}/equipments`).flush([]);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const settle = async () => {
      fixture.detectChanges();
      await fixture.whenStable();
    };
    const fill = (name: string, value: string) => {
      const input = element.querySelector<HTMLInputElement>(`[formcontrolname=${name}]`)!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
    };
    const submit = async () => {
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      await settle();
    };

    element.querySelector<HTMLInputElement>('[formcontrolname=notListed]')!.click();
    element.querySelector<HTMLInputElement>('[formcontrolname=unregistered]')!.click();
    await settle();
    fill('brandName', 'Lada');
    fill('modelName', 'Niva');
    await submit();
    http.expectNone('/api/v1/owner/parkings/p1/vehicles');
    expect(element.textContent).toContain('Ce champ est obligatoire');

    fill('vin', 'JTF123');
    await submit();
    const request = http.expectOne('/api/v1/owner/parkings/p1/vehicles');
    expect(JSON.parse(JSON.stringify(request.request.body))).toEqual({
      brandName: 'Lada',
      modelName: 'Niva',
      unregistered: true,
      vin: 'JTF123',
      equipmentIds: [],
    });
  });
});
