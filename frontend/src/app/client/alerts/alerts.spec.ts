import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { AuthSession } from '../../core/auth/auth-session';
import { CreateAlert } from '../../public/search/create-alert';
import { MyAlerts } from './my-alerts';
import { StopAlert } from './stop-alert';

const ME = 'http://localhost:8080/api/v1/me/search-alerts';
const PUBLIC = 'http://localhost:8080/api/v1/public/search-alerts';

function configure(extra: object[] = []) {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([]),
      provideTranslateService(),
      ...extra,
    ],
  });
  return TestBed.inject(HttpTestingController);
}

/** F-CLI-17 : créer, voir et arrêter une alerte de recherche. */
describe('Alertes de recherche', () => {
  it('mes alertes : la liste, puis la suppression d’une alerte', () => {
    const http = configure();
    const fixture = TestBed.createComponent(MyAlerts);
    fixture.detectChanges();
    http.expectOne(ME).flush([
      {
        id: 'a1',
        criteria: { type: 'LOCATION', city: 'dakar', category: ['4x4'] },
        createdAt: '2026-12-24T08:00:00Z',
      },
      { id: 'a2', name: 'Mes SUV', criteria: { type: 'VENTE' }, createdAt: '2026-12-24T08:00:00Z' },
    ]);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelectorAll('[data-alert-item]').length).toBe(2);
    expect(root.textContent).toContain('Mes SUV');

    (root.querySelector('[data-alert-delete]') as HTMLButtonElement).click();
    http.expectOne(`${ME}/a1`).flush(null);
    fixture.detectChanges();
    expect(root.querySelectorAll('[data-alert-item]').length).toBe(1);
  });

  it('mes alertes : un message quand il n’y en a aucune', () => {
    const http = configure();
    const fixture = TestBed.createComponent(MyAlerts);
    fixture.detectChanges();
    http.expectOne(ME).flush([]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-alerts-empty]')).not.toBeNull();
  });

  it('la recherche : une personne connectée enregistre l’alerte avec les critères en cours', () => {
    const http = configure([{ provide: AuthSession, useValue: { signedIn: signal(true) } }]);
    const fixture = TestBed.createComponent(CreateAlert);
    fixture.componentRef.setInput('criteria', { type: 'LOCATION', city: 'dakar', priceMax: 30000 });
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('[data-alert-create]') as HTMLButtonElement).click();

    const request = http.expectOne(ME);
    expect(request.request.body).toEqual({
      criteria: { type: 'LOCATION', city: 'dakar', priceMax: 30000 },
    });
    request.flush({ id: 'a1', criteria: {}, createdAt: '2026-12-24T08:00:00Z' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-alert-created]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('[data-alert-create]')).toBeNull();
  });

  it('la recherche : sans connexion, le bouton mène à la connexion et rien n’est envoyé', () => {
    const http = configure([{ provide: AuthSession, useValue: { signedIn: signal(false) } }]);
    const fixture = TestBed.createComponent(CreateAlert);
    fixture.componentRef.setInput('criteria', { type: 'LOCATION' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-alert-login]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('[data-alert-create]')).toBeNull();
    http.verify();
  });

  it('la recherche : au-delà du plafond, le refus du serveur est expliqué', () => {
    const http = configure([{ provide: AuthSession, useValue: { signedIn: signal(true) } }]);
    const fixture = TestBed.createComponent(CreateAlert);
    fixture.componentRef.setInput('criteria', { type: 'LOCATION' });
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('[data-alert-create]') as HTMLButtonElement).click();
    http
      .expectOne(ME)
      .flush({ code: 'ALERT_LIMIT', status: 409 }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('[data-alert-created]')).toBeNull();
  });

  it('le lien du message : l’alerte ne s’arrête qu’au clic', () => {
    const http = configure([
      {
        provide: ActivatedRoute,
        useValue: { snapshot: { paramMap: new Map([['token', 'abc123']]) } },
      },
    ]);
    const fixture = TestBed.createComponent(StopAlert);
    fixture.detectChanges();
    // Ouvrir la page n'envoie rien : un aperçu de lien ne supprime pas l'alerte.
    http.expectNone(`${PUBLIC}/abc123/stop`);

    (fixture.nativeElement.querySelector('[data-stop-confirm]') as HTMLButtonElement).click();
    http.expectOne(`${PUBLIC}/abc123/stop`).flush(null);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-stop-done]')).not.toBeNull();
  });
});
