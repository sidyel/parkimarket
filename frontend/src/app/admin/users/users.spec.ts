import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { AdminUser } from './user';
import { AdminUsers } from './users';

const USERS = '/api/v1/admin/users';
const ACCOUNT = {
  id: 'u1',
  firstName: 'Moussa',
  lastName: 'Ndiaye',
  phone: '+221772222222',
  status: 'ACTIF',
  roles: ['CLIENT'],
  createdAt: '2026-12-14T10:00:00Z',
};
const detail = (status: string, history: unknown[] = []) => ({
  account: { ...ACCOUNT, status },
  phoneVerified: true,
  emailVerified: false,
  identityVerified: false,
  noShowCount: 0,
  history,
});

describe('Utilisateurs vus par l’administrateur (F-ADM-10)', () => {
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
          useValue: { snapshot: { paramMap: convertToParamMap({ id: 'u1' }) } },
        },
      ],
    }),
  );

  it('cherche par nom et statut', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminUsers);
    http
      .expectOne(`${USERS}?page=0`)
      .flush({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;

    const input = element.querySelector<HTMLInputElement>('[formcontrolname=q]')!;
    input.value = 'moussa';
    input.dispatchEvent(new Event('input'));
    const select = element.querySelector<HTMLSelectElement>('[formcontrolname=status]')!;
    select.value = 'ACTIF';
    select.dispatchEvent(new Event('change'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));

    http
      .expectOne(`${USERS}?q=moussa&status=ACTIF&page=0`)
      .flush({ content: [ACCOUNT], page: 0, size: 20, totalElements: 1, totalPages: 1 });
    await fixture.whenStable();

    expect(element.textContent).toContain('Moussa Ndiaye');
    expect(element.textContent).toContain('Comptes trouvés : 1');
  });

  it('exige un motif avant de suspendre, puis relit la fiche', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AdminUser);
    http.expectOne(`${USERS}/u1`).flush(detail('ACTIF'));
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const settle = async () => {
      fixture.detectChanges();
      await fixture.whenStable();
    };
    const button = (text: string) =>
      [...element.querySelectorAll('button')].find((b) => b.textContent!.trim() === text)!;

    button('Suspendre le compte').click();
    await settle();
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    await settle();
    http.expectNone(`${USERS}/u1/suspend`);
    expect(element.textContent).toContain('Indiquez le motif.');

    const input = element.querySelector<HTMLInputElement>('[formcontrolname=reason]')!;
    input.value = 'Faux documents';
    input.dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne(`${USERS}/u1/suspend`);
    expect(request.request.body).toEqual({ reason: 'Faux documents' });
    request.flush(null);
    http
      .expectOne(`${USERS}/u1`)
      .flush(
        detail('SUSPENDU', [
          { action: 'USER_SUSPENDED', at: '2026-12-14T11:00:00Z', reason: 'Faux documents' },
        ]),
      );
    await settle();

    expect(element.textContent).toContain('Faux documents');
    expect(button('Réactiver le compte')).toBeDefined();
  });
});
