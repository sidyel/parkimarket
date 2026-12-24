import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { AdminPageEdit } from './admin-page-edit';
import { slugify } from './slugify';

describe('Pages de contenu côté administrateur (F-ADM-51, SEO-21)', () => {
  const params = new BehaviorSubject(convertToParamMap({}));

  function setup(id: string) {
    params.next(convertToParamMap({ id }));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
        {
          provide: ActivatedRoute,
          useValue: { paramMap: params },
        },
      ],
    });
    return TestBed.inject(HttpTestingController);
  }

  function type(element: HTMLElement, selector: string, value: string) {
    const input = element.querySelector<HTMLInputElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  it('slugify retire les accents et les signes, comme le serveur', () => {
    expect(slugify('Louer une voiture à l’aéroport AIBD')).toBe(
      'louer-une-voiture-a-l-aeroport-aibd',
    );
    expect(slugify('Cœur de Dakar !')).toBe('coeur-de-dakar');
  });

  it('une adresse de route émise deux fois n’efface pas la saisie en cours', async () => {
    setup('nouveau');
    const fixture = TestBed.createComponent(AdminPageEdit);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;

    type(element, '[data-title]', 'Louer à l’aéroport');
    params.next(convertToParamMap({ id: 'nouveau' }));
    await fixture.whenStable();

    expect(element.querySelector<HTMLInputElement>('[data-title]')!.value).toBe(
      'Louer à l’aéroport',
    );
    expect(element.querySelector<HTMLInputElement>('[data-slug]')!.value).toBe(
      'louer-a-l-aeroport',
    );
  });

  it('l’adresse d’un nouveau guide se préremplit d’après le titre, tant qu’on ne la modifie pas', async () => {
    setup('nouveau');
    const fixture = TestBed.createComponent(AdminPageEdit);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;

    type(element, '[data-title]', 'Importer une voiture');
    expect(element.querySelector<HTMLInputElement>('[data-slug]')!.value).toBe(
      'importer-une-voiture',
    );

    type(element, '[data-slug]', 'mon-guide');
    type(element, '[data-title]', 'Autre titre');
    expect(element.querySelector<HTMLInputElement>('[data-slug]')!.value).toBe('mon-guide');
  });

  it('seul le titre est obligatoire : sans lui, rien n’est envoyé', async () => {
    const http = setup('nouveau');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(AdminPageEdit);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;

    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    http.expectNone('/api/v1/admin/pages');

    type(element, '[data-title]', 'Guide');
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne('/api/v1/admin/pages');
    expect(request.request.body.title).toBe('Guide');
    expect(request.request.body.slug).toBe('guide');
    request.flush({ id: 'p1', slug: 'guide' });
    expect(navigate).toHaveBeenCalledWith(['/admin/pages', 'p1']);
  });

  it('une adresse déjà prise est signalée', async () => {
    const http = setup('nouveau');
    const fixture = TestBed.createComponent(AdminPageEdit);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    type(element, '[data-title]', 'CGU');
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    http
      .expectOne('/api/v1/admin/pages')
      .flush({ code: 'SLUG_TAKEN' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();

    expect(element.querySelector('[role=alert]')?.textContent).toContain(
      'Une page utilise déjà cette adresse.',
    );
  });

  it('après la création, un second « Enregistrer » modifie la page au lieu d’en créer une autre', async () => {
    const http = setup('nouveau');
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(AdminPageEdit);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    type(element, '[data-title]', 'Guide');
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    http.expectOne('/api/v1/admin/pages').flush({ id: 'p1', slug: 'guide' });

    // L'adresse devient /admin/pages/p1 : le composant n'est pas recréé.
    params.next(convertToParamMap({ id: 'p1' }));
    http.expectOne('/api/v1/admin/pages/p1').flush({
      id: 'p1',
      slug: 'guide',
      title: 'Guide',
      body: '',
      published: false,
    });
    fixture.detectChanges();
    expect(element.querySelector('[data-slug]')).toBeNull();

    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    const update = http.expectOne('/api/v1/admin/pages/p1');
    expect(update.request.method).toBe('PUT');
    update.flush({});
  });
});
