import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { ContentPage } from './content-page';

const PAGE = {
  slug: 'cgu',
  kind: 'LEGAL',
  title: 'Conditions générales',
  bodyHtml: '<h2>Article 1</h2><p>Texte</p>',
  excerpt: 'Article 1 Texte',
  updatedAt: '2026-12-23T10:00:00Z',
};

describe('Pages de contenu (F-ADM-51, SEO-21)', () => {
  function setup(data: object, params: object = {}) {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
        {
          provide: ActivatedRoute,
          useValue: { data: of(data), paramMap: of(convertToParamMap(params)) },
        },
      ],
    });
    return TestBed.inject(HttpTestingController);
  }

  it('affiche le titre et le texte d’une page publiée, adresse prise de la route', async () => {
    const http = setup({ slug: 'cgu' });
    const fixture = TestBed.createComponent(ContentPage);
    await fixture.whenStable();
    http.expectOne('/api/v1/public/pages/cgu').flush(PAGE);
    await fixture.whenStable();
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('h1')?.textContent).toContain('Conditions générales');
    expect(element.querySelector('.content__body h2')?.textContent).toBe('Article 1');
  });

  it('un guide se lit par son adresse dans /guides/:slug', async () => {
    const http = setup({}, { slug: 'importer-une-voiture' });
    const fixture = TestBed.createComponent(ContentPage);
    await fixture.whenStable();
    http
      .expectOne('/api/v1/public/pages/importer-une-voiture')
      .flush({ ...PAGE, slug: 'importer-une-voiture', kind: 'GUIDE', title: 'Importer' });
    await fixture.whenStable();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('h1')?.textContent).toContain(
      'Importer',
    );
  });

  it('le HTML du texte passe par le nettoyage d’Angular : un script n’est jamais exécuté', async () => {
    const http = setup({ slug: 'faq' });
    const fixture = TestBed.createComponent(ContentPage);
    await fixture.whenStable();
    http
      .expectOne('/api/v1/public/pages/faq')
      .flush({ ...PAGE, slug: 'faq', bodyHtml: '<p>ok</p><script>window.hacked=1</script>' });
    await fixture.whenStable();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('script')).toBeNull();
    expect((window as unknown as { hacked?: number }).hacked).toBeUndefined();
  });

  it('une page non publiée donne le message « page introuvable »', async () => {
    const http = setup({ slug: 'cgv' });
    const fixture = TestBed.createComponent(ContentPage);
    await fixture.whenStable();
    http
      .expectOne('/api/v1/public/pages/cgv')
      .flush({ code: 'NOT_FOUND' }, { status: 404, statusText: 'Not Found' });
    await fixture.whenStable();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      'Cette page n’existe pas.',
    );
  });
});
