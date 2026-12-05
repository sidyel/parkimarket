import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Registration, RegistrationChannelEnum, provideApi } from '../../../api';
import { provideI18n } from '../../../core/i18n/provide-i18n';
import { PendingRegistrationStore } from '../pending-registration.store';
import { Verify } from './verify';

const PENDING: Registration = {
  registrationId: 'id-1',
  channel: RegistrationChannelEnum.Sms,
  destination: '+221•••••••67',
  expiresAt: '2026-12-05T10:10:00Z',
};

describe('Verify (F-CLI-01, SEC-05)', () => {
  beforeEach(() => {
    sessionStorage.clear();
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

  async function render(pending: Registration | null = PENDING) {
    if (pending) {
      TestBed.inject(PendingRegistrationStore).set(pending);
    }
    const fixture = TestBed.createComponent(Verify);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const submit = async (code: string) => {
      const input = element.querySelector('input')!;
      input.value = code;
      input.dispatchEvent(new Event('input'));
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      await fixture.whenStable();
    };
    return { fixture, element, submit, http: TestBed.inject(HttpTestingController) };
  }

  it('rappelle où le code est parti', async () => {
    const { element } = await render();

    expect(element.textContent).toContain(
      'Nous vous avons envoyé un code par SMS au +221•••••••67',
    );
  });

  it('valide le compte et oublie l’inscription en attente', async () => {
    const { fixture, element, submit, http } = await render();

    await submit('123 456');
    const request = http.expectOne('/api/v1/auth/verify-otp');
    expect(request.request.body).toEqual({ registrationId: 'id-1', code: '123456' });
    request.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();

    expect(element.textContent).toContain('Votre compte est validé');
    expect(TestBed.inject(PendingRegistrationStore).pending()).toBeNull();
  });

  it('explique un code refusé', async () => {
    const { fixture, element, submit, http } = await render();

    await submit('000000');
    http
      .expectOne('/api/v1/auth/verify-otp')
      .flush({ code: 'OTP_INVALID' }, { status: 400, statusText: 'Bad Request' });
    await fixture.whenStable();

    expect(element.querySelector('.pm-field__error')!.textContent).toContain('Code incorrect');
  });

  it('demande un nouveau code et signale la limite (SEC-04)', async () => {
    const { fixture, element, http } = await render();
    const resend = () => {
      const button = [...element.querySelectorAll('button')].find((candidate) =>
        candidate.textContent!.includes('Renvoyer'),
      )!;
      button.click();
    };

    resend();
    http.expectOne('/api/v1/auth/resend-otp').flush(PENDING);
    await fixture.whenStable();
    expect(element.textContent).toContain('Un nouveau code vient d’être envoyé.');

    resend();
    http
      .expectOne('/api/v1/auth/resend-otp')
      .flush({ code: 'OTP_RATE_LIMITED' }, { status: 429, statusText: 'Too Many Requests' });
    await fixture.whenStable();
    expect(element.textContent).toContain('Trop de codes demandés');
  });

  it('renvoie vers l’inscription quand rien n’est en attente', async () => {
    const { element } = await render(null);

    expect(element.querySelector('a')!.getAttribute('href')).toBe('/inscription');
  });
});
