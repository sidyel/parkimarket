import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { AdminParkingFile } from './parking';

const URL = '/api/v1/admin/parkings/p1';

const fiche = (missingDocuments: string[]) => ({
  version: 3,
  ownerName: 'Cheikh Sow',
  ownerPhone: '+221770000000',
  submittedAt: '2026-12-14T10:00:00Z',
  badgeReady: false,
  establishment: {
    id: 'p1',
    name: 'Parc Fann',
    type: 'PARKING',
    status: 'EN_ATTENTE_VALIDATION',
    verified: false,
    documents: [],
    photos: [],
    missingDocuments,
  },
});

describe('Validation d’un établissement (F-ADM-11)', () => {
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

  async function screen(missingDocuments: string[]) {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminParkingFile);
    http.expectOne(URL).flush(fiche(missingDocuments));
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const button = (label: string) =>
      [...element.querySelectorAll('button')].find((b) => b.textContent?.trim() === label)!;
    const settle = async () => {
      fixture.detectChanges();
      await fixture.whenStable();
    };
    return { http, element, button, settle };
  }

  it('ne permet pas de valider un dossier incomplet', async () => {
    const { element, button } = await screen(['RCCM']);

    expect(button('Valider').disabled).toBe(true);
    expect(element.textContent).toContain('Il manque');
  });

  it('refuse avec un motif et la version lue, puis recharge si la fiche a changé', async () => {
    const { http, element, button, settle } = await screen([]);
    button('Refuser').click();
    await settle();
    button('Confirmer le refus').click();
    await settle();
    http.expectNone(`${URL}/reject`);

    const reason = element.querySelector<HTMLInputElement>('[formcontrolname=reason]')!;
    reason.value = 'Illisible';
    reason.dispatchEvent(new Event('input'));
    button('Confirmer le refus').click();
    const request = http.expectOne(`${URL}/reject`);
    expect(request.request.body).toEqual({ version: 3, reason: 'Illisible' });
    request.flush({ code: 'CONCURRENT_MODIFICATION' }, { status: 409, statusText: 'Conflict' });
    http.expectOne(URL).flush(fiche([]));
    await settle();

    expect(element.textContent).toContain('a changé entre-temps');
  });
});
