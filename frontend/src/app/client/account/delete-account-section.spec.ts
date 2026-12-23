import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideApi } from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { DeleteAccountSection } from './delete-account-section';

describe('Supprimer mon compte (F-CLI-06)', () => {
  const logout = vi.fn(() => ({ subscribe: (next: () => void) => next() }));

  function setup() {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
        { provide: AuthSession, useValue: { logout } },
      ],
    });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const fixture = TestBed.createComponent(DeleteAccountSection);
    return {
      fixture,
      navigate,
      http: TestBed.inject(HttpTestingController),
      element: fixture.nativeElement as HTMLElement,
    };
  }

  it('dit ce qui empêche la suppression et n’offre pas de confirmer', async () => {
    const { fixture, http, element } = setup();
    await fixture.whenStable();
    element.querySelector<HTMLButtonElement>('[data-delete-start]')!.click();
    http
      .expectOne('/api/v1/me/account/deletion-check')
      .flush({ deletable: false, reasons: ['OPEN_RENTAL', 'MONEY_OWED_TO_YOU'] });
    await fixture.whenStable();
    fixture.detectChanges();

    const reasons = [...element.querySelectorAll('[data-reasons] li')].map((li) => li.textContent);
    expect(reasons).toEqual([
      'Une location est en cours ou à venir.',
      'De l’argent doit encore vous être versé ou remboursé.',
    ]);
    expect(element.querySelector('[data-delete-confirm]')).toBeNull();
  });

  it('sans obstacle, le mot de passe confirme puis la personne est déconnectée', async () => {
    const { fixture, http, element, navigate } = setup();
    await fixture.whenStable();
    element.querySelector<HTMLButtonElement>('[data-delete-start]')!.click();
    http.expectOne('/api/v1/me/account/deletion-check').flush({ deletable: true, reasons: [] });
    await fixture.whenStable();
    fixture.detectChanges();

    const password = element.querySelector<HTMLInputElement>('input[type=password]')!;
    password.value = 'Dakar2026';
    password.dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne('/api/v1/me/account/delete');
    expect(request.request.body).toEqual({ password: 'Dakar2026' });
    request.flush(null, { status: 204, statusText: 'No Content' });

    expect(logout).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith('/');
  });

  it('un mot de passe faux est signalé et le compte reste', async () => {
    const { fixture, http, element, navigate } = setup();
    await fixture.whenStable();
    element.querySelector<HTMLButtonElement>('[data-delete-start]')!.click();
    http.expectOne('/api/v1/me/account/deletion-check').flush({ deletable: true, reasons: [] });
    await fixture.whenStable();
    fixture.detectChanges();
    const password = element.querySelector<HTMLInputElement>('input[type=password]')!;
    password.value = 'faux';
    password.dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    http
      .expectOne('/api/v1/me/account/delete')
      .flush({ code: 'CURRENT_PASSWORD_INVALID' }, { status: 400, statusText: 'Bad Request' });
    fixture.detectChanges();

    expect(element.querySelector('[role=alert]')).not.toBeNull();
    expect(navigate).not.toHaveBeenCalled();
  });
});
