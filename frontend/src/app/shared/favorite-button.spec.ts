import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideApi } from '../api';
import { AuthSession } from '../core/auth/auth-session';
import { provideI18n } from '../core/i18n/provide-i18n';
import { Tracking } from '../core/tracking/tracking';
import { FavoriteButton } from './favorite-button';

@Component({
  imports: [FavoriteButton],
  template: '<pm-favorite-button listingId="l1" />',
})
class Host {}

describe('Favori (F-CLI-16)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
        {
          provide: AuthSession,
          useValue: { signedIn: signal(true), ready: Promise.resolve(true) },
        },
        { provide: Tracking, useValue: { event: vi.fn() } },
      ],
    }),
  );

  it('une liste lue avant le clic mais reçue après ne défait pas le favori', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const list = http.expectOne('/api/v1/me/favorites');
    const button = (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>(
      '[data-favorite]',
    )!;

    // La personne clique avant que la liste ne soit arrivée ; l'ajout aboutit d'abord.
    button.click();
    await fixture.whenStable();
    http.expectOne({ method: 'PUT', url: '/api/v1/me/favorites/l1' }).flush(null);
    fixture.detectChanges();
    expect(button.getAttribute('aria-pressed')).toBe('true');

    // La liste, lue avant l'ajout, arrive en retard : elle est périmée.
    list.flush([]);
    fixture.detectChanges();
    expect(button.getAttribute('aria-pressed')).toBe('true');
  });

  it('sans clic, la liste dit si l’annonce est déjà en favori', () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    http.expectOne('/api/v1/me/favorites').flush([{ listingId: 'l1' }]);
    fixture.detectChanges();
    const button = (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>(
      '[data-favorite]',
    )!;
    expect(button.getAttribute('aria-pressed')).toBe('true');
  });

  it('un clic avant la restauration de la connexion n’envoie pas vers la page de connexion', async () => {
    let restored!: () => void;
    const signedIn = signal(false);
    TestBed.overrideProvider(AuthSession, {
      useValue: {
        signedIn,
        ready: new Promise<boolean>((resolve) => {
          restored = () => {
            signedIn.set(true);
            resolve(true);
          };
        }),
      },
    });
    const http = TestBed.inject(HttpTestingController);
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const button = (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>(
      '[data-favorite]',
    )!;

    button.click(); // la connexion de la personne n'est pas encore retrouvée
    restored();
    await fixture.whenStable();
    http.expectOne({ method: 'PUT', url: '/api/v1/me/favorites/l1' }).flush(null);
    fixture.detectChanges();

    expect(navigate).not.toHaveBeenCalled();
    expect(button.getAttribute('aria-pressed')).toBe('true');
  });
});
