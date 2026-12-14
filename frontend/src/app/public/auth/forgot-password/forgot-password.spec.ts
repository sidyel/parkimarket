import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideApi } from '../../../api';
import { provideI18n } from '../../../core/i18n/provide-i18n';
import { ForgotPassword } from './forgot-password';

describe('ForgotPassword (F-CLI-03)', () => {
  beforeEach(() => {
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
    const fixture = TestBed.createComponent(ForgotPassword);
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
    const askCode = async () => {
      await submit('77 123 45 67');
      const request = http.expectOne('/api/v1/auth/forgot-password');
      expect(request.request.body).toEqual({ identifier: '+221771234567' });
      request.flush(null, { status: 202, statusText: 'Accepted' });
      await fixture.whenStable();
    };
    return { fixture, element, http, submit, askCode };
  }

  it('demande un code sans dire si le compte existe', async () => {
    const { element, askCode } = await render();

    await askCode();

    expect(element.textContent).toContain('Si un compte correspond');
  });

  it('enregistre le nouveau mot de passe avec le code', async () => {
    const { fixture, element, http, submit, askCode } = await render();
    await askCode();

    await submit('123 456', 'Thies2027', 'Thies2027');
    const request = http.expectOne('/api/v1/auth/reset-password');
    expect(request.request.body).toEqual({
      identifier: '+221771234567',
      code: '123456',
      newPassword: 'Thies2027',
    });
    request.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();

    expect(element.textContent).toContain('Votre mot de passe est changé.');
  });

  it('explique un code refusé', async () => {
    const { fixture, element, http, submit, askCode } = await render();
    await askCode();

    await submit('000000', 'Thies2027', 'Thies2027');
    http
      .expectOne('/api/v1/auth/reset-password')
      .flush({ code: 'OTP_INVALID' }, { status: 400, statusText: 'Bad Request' });
    await fixture.whenStable();

    expect(element.textContent).toContain('Code incorrect.');
  });

  it('saisit un code déjà reçu sans en demander un autre (F-ADM-10)', async () => {
    const { fixture, element, http } = await render();
    const input = element.querySelector('input')!;
    input.value = '77 123 45 67';
    input.dispatchEvent(new Event('input'));

    [...element.querySelectorAll('button')]
      .find((button) => button.textContent!.includes('J’ai déjà un code'))!
      .click();
    fixture.detectChanges();
    await fixture.whenStable();

    http.expectNone('/api/v1/auth/forgot-password');
    expect(element.querySelector('[formcontrolname=code]')).not.toBeNull();
  });
});
