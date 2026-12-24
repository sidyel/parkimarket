import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Meta } from '@angular/platform-browser';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { LandingPage } from './landing-page';

const LANDING = {
  type: 'LOCATION',
  cityName: 'Dakar',
  citySlug: 'dakar',
  categoryName: '4x4',
  categorySlug: '4x4',
  listings: 5,
  establishments: 2,
  minPrice: 45000,
  indexable: true,
  intro: '5 annonces de type 4x4 à Dakar. Les prix démarrent à 45 000 FCFA par jour.',
  path: '/location/4x4/dakar',
};

describe('Pages ville × catégorie (SEO-20)', () => {
  function setup() {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
        {
          provide: ActivatedRoute,
          useValue: {
            data: of({ type: 'location' }),
            paramMap: of(convertToParamMap({ categorie: '4x4', ville: 'dakar' })),
          },
        },
      ],
    });
    return TestBed.inject(HttpTestingController);
  }

  async function load(landing: object) {
    const http = setup();
    const fixture = TestBed.createComponent(LandingPage);
    await fixture.whenStable();
    http.expectOne('/api/v1/public/landings/location/4x4/dakar').flush(landing);
    http
      .expectOne((request) => request.url === '/api/v1/public/listings')
      .flush({ items: [], total: 0, page: 1, pageSize: 20 });
    await fixture.whenStable();
    http
      .match((request) => request.url.includes('/seo'))
      .forEach((request) =>
        request.flush({
          siteUrl: 'https://parkimarket.sn',
          siteName: 'ParkiMarket',
          templates: {},
        }),
      );
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, element: fixture.nativeElement as HTMLElement, http };
  }

  it('affiche le titre, le texte construit sur les vraies données et la FAQ', async () => {
    const { element } = await load(LANDING);

    expect(element.querySelector('[data-landing-title]')?.textContent).toContain(
      'Location 4x4 à Dakar',
    );
    expect(element.querySelector('[data-landing-intro]')?.textContent).toContain(
      '45 000 FCFA par jour',
    );
    expect(element.querySelectorAll('.landing__question')).toHaveLength(3);
    expect(element.querySelector('.landing__question summary')?.textContent).toContain('4x4');
    expect(element.querySelector('.landing__question p')?.textContent).toMatch(/45.000.FCFA/);
  });

  it('au-dessus du seuil la page est indexée, en dessous elle ne l’est pas', async () => {
    await load(LANDING);
    expect(TestBed.inject(Meta).getTag('name="robots"')?.content).toBe('index, follow');

    TestBed.resetTestingModule();
    await load({ ...LANDING, listings: 2, indexable: false });
    expect(TestBed.inject(Meta).getTag('name="robots"')?.content).toBe('noindex, follow');
  });

  it('sans annonce, ni texte inventé ni FAQ', async () => {
    const { element } = await load({ ...LANDING, listings: 0, indexable: false, intro: '' });

    expect(element.querySelector('[data-landing-intro]')).toBeNull();
    expect(element.querySelector('.landing__faq')).toBeNull();
    expect(element.querySelector('.landing__empty')).not.toBeNull();
  });

  it('une ville ou une catégorie inconnue donne la page introuvable', async () => {
    const http = setup();
    const fixture = TestBed.createComponent(LandingPage);
    await fixture.whenStable();
    http
      .expectOne('/api/v1/public/landings/location/4x4/dakar')
      .flush({ code: 'NOT_FOUND' }, { status: 404, statusText: 'Not Found' });
    http.match((request) => request.url === '/api/v1/public/listings');
    await fixture.whenStable();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('h1')?.textContent).toContain(
      'n’existe pas',
    );
  });
});
