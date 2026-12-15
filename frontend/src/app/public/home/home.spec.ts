import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Meta, Title } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { Home } from './home';

describe('Accueil (F-CLI-10, SEO-22)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
      ],
    }),
  );

  function create() {
    const fixture = TestBed.createComponent(Home);
    const http = TestBed.inject(HttpTestingController);
    http
      .expectOne('/api/v1/public/referentials/cities')
      .flush([{ id: 'c1', name: 'Dakar', slug: 'dakar' }]);
    http
      .expectOne('/api/v1/public/referentials/categories')
      .flush([{ id: 'k1', name: 'SUV', slug: 'suv' }]);
    http.expectOne('/api/v1/public/seo').flush({
      siteUrl: 'https://parkimarket.sn',
      siteName: 'ParkiMarket',
      templates: {
        'home.title': '{site} – Louer ou acheter un véhicule au Sénégal',
        'home.description': 'Des véhicules au Sénégal.',
      },
    });
    return { fixture, http, element: fixture.nativeElement as HTMLElement };
  }

  it('définit le titre et la description de la page', () => {
    create();

    // SEO-03 : le modèle de l'administrateur, avec l'adresse canonique de SEO-01.
    expect(TestBed.inject(Title).getTitle()).toBe(
      'ParkiMarket – Louer ou acheter un véhicule au Sénégal',
    );
    expect(TestBed.inject(Meta).getTag('name="description"')?.content).toContain('Sénégal');
    expect(document.head.querySelector('link[rel="canonical"]')?.getAttribute('href')).toBe(
      'https://parkimarket.sn/',
    );
  });

  it('propose la recherche, les catégories et les liens vers les villes', async () => {
    const { fixture, http, element } = create();
    http.expectOne('/api/v1/public/home').flush({
      featured: [],
      parkings: [],
      cities: [{ slug: 'dakar', name: 'Dakar', rentals: 2, sales: 0 }],
    });
    await fixture.whenStable();

    expect(element.querySelectorAll('button[type=submit]')).toHaveLength(1);
    expect(element.textContent).toContain('SUV');
    const links = [...element.querySelectorAll('nav a')].map((a) => a.getAttribute('href'));
    expect(links).toEqual(['/location-voiture/dakar']);
    expect(element.textContent).toContain('Aucune annonce pour le moment');
  });
});
