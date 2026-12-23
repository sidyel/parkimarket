import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { AuthSession } from '../../core/auth/auth-session';
import { SpotSearch } from './spot-search';

const API = 'http://localhost:8080/api/v1';

const spot = {
  id: 's1',
  number: 'A1',
  zoneName: 'Principale',
  type: 'COUVERTE',
  size: 'VOITURE',
  pricePerHour: 500,
  pricePerMonth: 60000,
  parkingId: 'p1',
  parkingName: 'Parking Plateau',
  parkingSlug: 'parking-plateau',
  cityName: 'Dakar',
};

/** F-CLI-40, F-CLI-41, F-CLI-42 : chercher, choisir, réserver. */
describe('SpotSearch', () => {
  function render(signedIn: boolean) {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        provideTranslateService(),
        { provide: AuthSession, useValue: { signedIn: signal(signedIn) } },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(SpotSearch);
    fixture.detectChanges();
    http.expectOne((req) => req.url === `${API}/public/referentials/cities`).flush([]);
    http.expectOne((req) => req.url === `${API}/public/spots/search`).flush([spot]);
    http
      .expectOne(`${API}/public/spots/cancellation-terms`)
      .flush({ windowHours: 24, beforePercent: 100, afterPercent: 50 });
    fixture.detectChanges();
    return { fixture, http, root: fixture.nativeElement as HTMLElement };
  }

  it('affiche les places libres avec leurs tarifs', () => {
    const { root } = render(true);
    expect(root.querySelectorAll('[data-spot-result]').length).toBe(1);
  });

  it('propose seulement les durées que la place tarife, abonnement compris', () => {
    const { root, fixture } = render(true);
    (root.querySelector('[data-spot-choose]') as HTMLButtonElement).click();
    fixture.detectChanges();
    const options = Array.from(
      root.querySelectorAll<HTMLOptionElement>('[data-booking-unit] option'),
    ).map((option) => option.value);
    expect(options).toEqual(['HEURE', 'MOIS', 'ABONNEMENT']);
  });

  it('envoie vers la connexion quand la personne n’est pas connectée', async () => {
    const { root, fixture } = render(false);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    (root.querySelector('[data-spot-choose]') as HTMLButtonElement).click();
    fixture.detectChanges();
    (root.querySelector('[data-spot-booking]') as HTMLFormElement).dispatchEvent(
      new Event('submit'),
    );
    expect(navigate).toHaveBeenCalledWith(['/connexion'], expect.anything());
  });

  it('F-CLI-41 : la règle d’annulation d’un mois est montrée avant de réserver, pas pour l’heure', async () => {
    const { root, fixture } = render(true);
    (root.querySelector('[data-spot-choose]') as HTMLButtonElement).click();
    fixture.detectChanges();
    await fixture.whenStable(); // ngModel écrit sa valeur de départ après le premier affichage
    expect(root.querySelector('[data-cancel-terms]')).toBeNull();
    const select = root.querySelector('[data-booking-unit]') as HTMLSelectElement;
    select.selectedIndex = 1; // MOIS
    select.dispatchEvent(new Event('change'));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(root.querySelector('[data-cancel-terms]')?.textContent).toContain('spotSearch.terms');
  });
});
