import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Me, provideApi } from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { CLIENT, sessionOf } from '../../core/testing/session.fixture';
import { Account } from './account';

describe('Mon compte (F-CLI-04)', () => {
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

  async function render(user: Partial<Me> = {}) {
    const http = TestBed.inject(HttpTestingController);
    const session = TestBed.inject(AuthSession);
    session.login('+221771234567', 'Dakar2026').subscribe();
    http.expectOne('/api/v1/auth/login').flush(sessionOf(user));
    const fixture = TestBed.createComponent(Account);
    http.expectOne('/api/v1/public/profile-options').flush({ locales: ['fr'], photoMaxBytes: 10 });
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const fill = (selector: string, value: string) => {
      const input = element.querySelector<HTMLInputElement>(selector)!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
    };
    const submit = async (section: string) => {
      element.querySelector(`${section} form`)!.dispatchEvent(new Event('submit'));
      await fixture.whenStable();
    };
    const click = async (section: string, label: string) => {
      const buttons = [...element.querySelectorAll<HTMLButtonElement>(`${section} button`)];
      buttons.find((button) => button.textContent!.trim() === label)!.click();
      await fixture.whenStable();
    };
    return { fixture, element, http, session, fill, submit, click };
  }

  it('enregistre le profil sans envoyer une date vide', async () => {
    const { fixture, element, http, session, fill, submit } = await render();

    fill('[formcontrolname="city"]', 'Thiès');
    await submit('pm-profile-section');
    const request = http.expectOne('/api/v1/me');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body.city).toBe('Thiès');
    expect(request.request.body.birthDate).toBeUndefined();
    request.flush({ ...CLIENT, city: 'Thiès' });
    await fixture.whenStable();

    expect(element.textContent).toContain('Vos informations sont enregistrées.');
    expect(session.user()?.city).toBe('Thiès');
  });

  it('refuse une photo trop lourde avant de l’envoyer (SEC-06)', async () => {
    const { fixture, element, http } = await render();
    const picker = element.querySelector<HTMLInputElement>('input[type="file"]')!;
    Object.defineProperty(picker, 'files', { value: [new File(['x'.repeat(11)], 'moi.png')] });

    picker.dispatchEvent(new Event('change'));
    await fixture.whenStable();

    expect(element.textContent).toContain('Cette photo est trop lourde');
    http.expectNone('/api/v1/me/photo');
  });

  it('applique la nouvelle adresse après le code reçu', async () => {
    const { fixture, element, http, session, fill, submit, click } = await render();
    const section = 'pm-email-section';

    await click(section, 'Ajouter une adresse');
    fill(`${section} [formcontrolname="email"]`, 'awa@example.sn');
    fill(`${section} [formcontrolname="password"]`, 'Dakar2026');
    await submit(section);
    http.expectOne('/api/v1/me/email').flush({ expiresAt: '2026-12-06T10:10:00Z' });
    await fixture.whenStable();
    expect(session.user()?.email).toBeUndefined();

    fill(`${section} [formcontrolname="code"]`, '123456');
    await submit(section);
    const request = http.expectOne('/api/v1/me/email/confirm');
    expect(request.request.body).toEqual({ code: '123456' });
    request.flush({ ...CLIENT, email: 'awa@example.sn', emailVerified: true });
    await fixture.whenStable();

    expect(element.textContent).toContain('awa@example.sn · vérifiée');
  });
});
