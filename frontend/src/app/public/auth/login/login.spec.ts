import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { provideApi } from '../../../api';
import { provideI18n } from '../../../core/i18n/provide-i18n';
import { sessionOf } from '../../../core/testing/session.fixture';
import { Login } from './login';

describe('Login (F-CLI-02)', () => {
  let query: Record<string, string> = {};

  beforeEach(() => {
    localStorage.clear();
    query = {};
    TestBed.configureTestingModule({
      providers: [
        provideI18n(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
        {
          provide: ActivatedRoute,
          useFactory: () => ({ snapshot: { queryParamMap: convertToParamMap(query) } }),
        },
      ],
    });
  });

  async function render() {
    const fixture = TestBed.createComponent(Login);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const submit = async (identifier: string, password: string) => {
      const [first, second] = element.querySelectorAll('input');
      first.value = identifier;
      first.dispatchEvent(new Event('input'));
      second.value = password;
      second.dispatchEvent(new Event('input'));
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      await fixture.whenStable();
    };
    return { fixture, element, submit, navigate, http: TestBed.inject(HttpTestingController) };
  }

  it('complète un numéro sénégalais avec son indicatif', async () => {
    const { submit, http, navigate } = await render();

    await submit('77 123 45 67', 'Dakar2026');
    const request = http.expectOne('/api/v1/auth/login');
    expect(request.request.body).toEqual({ identifier: '+221771234567', password: 'Dakar2026' });
    request.flush(sessionOf());

    expect(navigate).toHaveBeenCalledWith('/');
  });

  it('retourne à la page demandée, jamais vers un autre site', async () => {
    query = { retour: '//exemple.org' };
    const { submit, http, navigate } = await render();

    await submit('awa@example.sn', 'Dakar2026');
    http.expectOne('/api/v1/auth/login').flush(sessionOf());

    expect(navigate).toHaveBeenCalledWith('/');
  });

  it('envoie au changement de mot de passe quand il est exigé', async () => {
    query = { retour: '/mon-compte' };
    const { submit, http, navigate } = await render();

    await submit('awa@example.sn', 'Dakar2026');
    http.expectOne('/api/v1/auth/login').flush(sessionOf({ mustChangePassword: true }));

    expect(navigate).toHaveBeenCalledWith('/changer-mot-de-passe');
  });

  it('explique un refus', async () => {
    const { fixture, element, submit, http } = await render();

    await submit('77 123 45 67', 'Faux2026');
    http
      .expectOne('/api/v1/auth/login')
      .flush({ code: 'INVALID_CREDENTIALS' }, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();

    expect(element.querySelector('[role="alert"]')!.textContent).toContain(
      'Identifiant ou mot de passe incorrect.',
    );
  });
});
