import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Meta, Title } from '@angular/platform-browser';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { LAUNCH_FEATURES } from '../../core/testing/features.fixture';
import { Home } from './home';

describe('Home', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [provideI18n(), provideHttpClient(), provideHttpClientTesting(), provideApi('')],
    }),
  );

  function create() {
    const fixture = TestBed.createComponent(Home);
    const request = TestBed.inject(HttpTestingController).expectOne('/api/v1/public/features');
    return { fixture, request, element: fixture.nativeElement as HTMLElement };
  }

  it('définit le titre et la description de la page', () => {
    create();

    expect(TestBed.inject(Title).getTitle()).toContain('ParkiMarket');
    expect(TestBed.inject(Meta).getTag('name="description"')?.content).toContain('Sénégal');
  });

  it('affiche l’état de chaque module lu depuis l’API (9.7)', async () => {
    const { fixture, request, element } = create();
    request.flush(LAUNCH_FEATURES);
    await fixture.whenStable();

    const items = [...element.querySelectorAll('li')].map((item) =>
      item.textContent!.replace(/\s+/g, ' ').trim(),
    );
    expect(items).toHaveLength(6);
    expect(items).toContain('Paiement sécurisé Activé');
    expect(items).toContain('Appels d’offres Désactivé');
  });

  it('explique quoi faire quand l’API ne répond pas', async () => {
    const { fixture, request, element } = create();
    request.flush(null, { status: 500, statusText: 'Error' });
    await fixture.whenStable();

    expect(element.querySelector('[role="alert"]')!.textContent).toContain('réessayez');
  });
});
