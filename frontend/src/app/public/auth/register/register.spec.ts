import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideApi } from '../../../api';
import { provideI18n } from '../../../core/i18n/provide-i18n';
import { PendingRegistrationStore } from '../pending-registration.store';
import { Register } from './register';

const OPTIONS = { smsCountries: ['SN'], passwordMinLength: 8, otpLength: 6 };

describe('Register (F-CLI-01)', () => {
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

  async function render(options: object = OPTIONS) {
    const fixture = TestBed.createComponent(Register);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/v1/public/registration-options').flush(options);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;

    const control = <T extends HTMLInputElement | HTMLSelectElement>(name: string) =>
      element.querySelector<T>(`[formcontrolname="${name}"]`)!;
    const type = (name: string, value: string) => {
      const field = control(name);
      field.value = value;
      field.dispatchEvent(new Event(field.tagName === 'SELECT' ? 'change' : 'input'));
    };
    const submit = async () => {
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      await fixture.whenStable();
    };
    const errors = () =>
      [...element.querySelectorAll('.pm-field__error')].map((error) => error.textContent!.trim());
    const fill = (phone = '77 123 45 67') => {
      type('firstName', 'Awa');
      type('lastName', 'Diop');
      type('phone', phone);
      type('password', 'Dakar2026');
    };
    return { fixture, http, element, control, type, submit, errors, fill };
  }

  it('F-CLI-01 : une fois les CGU publiées, l’inscription vaut acceptation, sans case à cocher', async () => {
    const { element } = await render({ ...OPTIONS, termsPublished: true });

    expect(element.querySelector('[data-terms]')?.textContent).toContain(
      'En vous inscrivant, vous acceptez les',
    );
    expect(element.querySelector('[data-terms] a')?.getAttribute('href')).toBe('/cgu');
    expect(element.querySelector('input[type=checkbox]')).toBeNull();
  });

  it('F-CLI-01 : sans CGU publiées, aucune mention d’acceptation', async () => {
    const { element } = await render({ ...OPTIONS, termsPublished: false });

    expect(element.querySelector('[data-terms]')).toBeNull();
  });

  it('propose le Sénégal et son indicatif par défaut', async () => {
    const { element, control } = await render();

    expect(control('country').value).toBe('SN');
    expect(element.textContent).toContain('+221 est ajouté automatiquement');
  });

  it('dit quoi corriger sans appeler l’API', async () => {
    const { http, submit, errors } = await render();

    await submit();

    expect(errors()).toHaveLength(4);
    http.expectNone('/api/v1/auth/register');
  });

  it('refuse un mot de passe sans chiffre (SEC-01)', async () => {
    const { fill, type, submit, errors, http } = await render();
    fill();
    type('password', 'motdepasse');

    await submit();

    expect(errors()).toHaveLength(1);
    http.expectNone('/api/v1/auth/register');
  });

  it('envoie le numéro au format international puis ouvre la saisie du code', async () => {
    const { fill, submit, http } = await render();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    fill();

    await submit();
    const request = http.expectOne('/api/v1/auth/register');
    expect(request.request.body).toEqual({
      firstName: 'Awa',
      lastName: 'Diop',
      phone: '+221771234567',
      email: undefined,
      password: 'Dakar2026',
    });
    const registration = {
      registrationId: 'id-1',
      channel: 'SMS',
      destination: '+221•••••••67',
      expiresAt: '2026-12-05T10:10:00Z',
    };
    request.flush(registration);

    expect(TestBed.inject(PendingRegistrationStore).pending()).toEqual(registration);
    expect(navigate).toHaveBeenCalledWith('/verification');
  });

  it('exige une adresse e-mail pour un pays sans SMS', async () => {
    const { fixture, fill, type, submit, errors, element, http } = await render();
    type('country', 'FR');
    await fixture.whenStable();
    fill('06 12 34 56 78');
    expect(element.textContent).toContain('le code arrivera par e-mail');

    await submit();

    expect(errors()).toEqual(['Indiquez une adresse e-mail pour recevoir votre code.']);
    http.expectNone('/api/v1/auth/register');
  });

  it('place le refus de l’API sous le champ concerné', async () => {
    const { fixture, fill, submit, errors, http } = await render();
    fill();
    await submit();

    http
      .expectOne('/api/v1/auth/register')
      .flush({ code: 'INVALID_PHONE' }, { status: 400, statusText: 'Bad Request' });
    await fixture.whenStable();

    expect(errors()).toEqual(['Ce numéro n’est pas valide. Vérifiez le pays et les chiffres.']);
  });
});
