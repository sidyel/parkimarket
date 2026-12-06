import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { sessionOf } from '../../core/testing/session.fixture';
import { ChangePassword } from './change-password';

describe('ChangePassword (SEC-01, SEC-02)', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideI18n(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
      ],
    });
  });

  async function render() {
    const fixture = TestBed.createComponent(ChangePassword);
    const http = TestBed.inject(HttpTestingController);
    http
      .expectOne('/api/v1/public/registration-options')
      .flush({ smsCountries: ['SN'], passwordMinLength: 8, otpLength: 6 });
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const submit = async (...values: string[]) => {
      element.querySelectorAll('input').forEach((input, index) => {
        input.value = values[index];
        input.dispatchEvent(new Event('input'));
      });
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      await fixture.whenStable();
    };
    return { fixture, element, http, submit };
  }

  it('refuse une confirmation différente sans appeler l’API', async () => {
    const { element, submit, http } = await render();

    await submit('Ancien2026', 'Nouveau2027', 'Nouveau2028');

    expect(element.textContent).toContain('Les deux saisies sont différentes.');
    http.expectNone('/api/v1/me/password');
  });

  it('enregistre le nouveau mot de passe', async () => {
    const { fixture, element, submit, http } = await render();

    await submit('Ancien2026', 'Nouveau2027', 'Nouveau2027');
    const request = http.expectOne('/api/v1/me/password');
    expect(request.request.body).toEqual({
      currentPassword: 'Ancien2026',
      newPassword: 'Nouveau2027',
    });
    request.flush(sessionOf());
    await fixture.whenStable();

    expect(element.textContent).toContain('Votre mot de passe est changé.');
  });
});
