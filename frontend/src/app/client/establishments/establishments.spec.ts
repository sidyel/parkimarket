import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { EstablishmentDossier } from './establishment-dossier';
import { EstablishmentRequest } from './establishment-request';

const MINE = '/api/v1/me/establishments';
const REFERENTIALS = '/api/v1/public/referentials';

describe('Établissements du compte (F-PRO-01)', () => {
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
          useValue: { snapshot: { paramMap: convertToParamMap({ id: 'p1' }) } },
        },
      ],
    }),
  );

  it('signale les champs obligatoires puis envoie la demande', async () => {
    // Sans identifiant dans l'adresse : une nouvelle demande, pas une correction.
    TestBed.overrideProvider(ActivatedRoute, {
      useValue: { snapshot: { paramMap: convertToParamMap({}) } },
    });
    const http = TestBed.inject(HttpTestingController);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(EstablishmentRequest);
    http.expectOne(`${REFERENTIALS}/cities`).flush([{ id: 'c1', name: 'Dakar' }]);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const settle = async () => {
      fixture.detectChanges();
      await fixture.whenStable();
    };
    const send = async () => {
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      await settle();
    };

    await send();
    http.expectNone(MINE);
    expect(element.textContent).toContain('Ce champ est obligatoire.');

    const fill = (name: string, value: string) => {
      const input = element.querySelector<HTMLInputElement>(`[formcontrolname=${name}]`)!;
      input.value = value;
      input.dispatchEvent(new Event(input.tagName === 'SELECT' ? 'change' : 'input'));
    };
    fill('name', 'Parc Fann');
    fill('ninea', '001');
    fill('rccm', 'SN-1');
    fill('phone', '+221338000000');
    fill('cityId', 'c1');
    fill('address', 'Rue 10');
    http.expectOne(`${REFERENTIALS}/districts?parentId=c1`).flush([]);
    await send();

    const request = http.expectOne(MINE);
    expect(request.request.body).toMatchObject({
      type: 'PARKING',
      name: 'Parc Fann',
      cityId: 'c1',
    });
    expect(request.request.body.districtId).toBeUndefined();
    request.flush({ id: 'p1' });
    expect(navigate).toHaveBeenCalledWith(['/mes-etablissements', 'p1']);
  });

  it('montre un dossier incomplet, sans adresse pour les documents', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(EstablishmentDossier);
    http.expectOne(`${MINE}/p1`).flush({
      id: 'p1',
      name: 'Parc Fann',
      type: 'PARKING',
      status: 'EN_ATTENTE_VALIDATION',
      documents: [{ id: 'd1', type: 'NINEA' }],
      photos: [],
      missingDocuments: ['RCCM', 'CNI_GERANT'],
    });
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('Dossier incomplet');
    expect(element.textContent).toContain('Remplacer');
    expect(element.querySelectorAll('input[type=file]').length).toBe(5);
    expect(element.querySelector('a[href*="documents"]')).toBeNull();
  });
});
