import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { PublicListingsService, PublicMapService } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { MapPage } from './map-page';

describe('Carte des établissements (F-CLI-13)', () => {
  it('sans clé de carte, affiche un message et ne charge aucune tuile', async () => {
    const getMap = vi.fn(() => of({ enabled: false, points: [] }));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        { provide: PublicMapService, useValue: { getMap } },
      ],
    });
    const fixture = TestBed.createComponent(MapPage);
    await fixture.whenStable();
    fixture.detectChanges();

    const element: HTMLElement = fixture.nativeElement;
    expect(element.querySelector('[data-map-off]')?.textContent).toContain('pas disponible');
    expect(element.querySelector('[data-near-me]')).toBeNull();
    expect(element.querySelector('[data-map]')?.hasAttribute('hidden')).toBe(true);
    expect(element.querySelector('.leaflet-tile')).toBeNull();
  });

  it('« Autour de moi » trie la liste des annonces par distance depuis la position du visiteur', async () => {
    const getMap = vi.fn(() => of({ enabled: true, points: [] }));
    const card = (id: string, distanceKm: number) => ({
      id,
      type: 'LOCATION',
      title: `Voiture ${id}`,
      path: `/vehicule/${id}`,
      price: 30000,
      withChauffeur: false,
      cityName: 'Dakar',
      parkingName: 'Parc',
      parkingSlug: 'parc',
      verified: true,
      distanceKm,
    });
    const searchListings = vi.fn(() =>
      of({ items: [card('a', 1.2), card('b', 8.5)], total: 2, page: 1, pageSize: 20 }),
    );
    vi.stubGlobal('navigator', {
      ...navigator,
      geolocation: {
        getCurrentPosition: (ok: (p: unknown) => void) =>
          ok({ coords: { latitude: 14.69, longitude: -17.44 } }),
      },
    });
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        { provide: PublicMapService, useValue: { getMap } },
        {
          provide: PublicListingsService,
          useValue: { searchListings, getCompareLimit: () => of({ max: 3 }) },
        },
      ],
    });
    const fixture = TestBed.createComponent(MapPage);
    await fixture.whenStable();
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    (element.querySelector('[data-near-me]') as HTMLButtonElement).click();
    fixture.detectChanges();

    const args = (searchListings.mock.calls[0] as unknown[]).slice();
    expect(args[16]).toBe('DISTANCE');
    expect(args[19]).toBe(14.69);
    expect(args[20]).toBe(-17.44);
    const distances = Array.from(element.querySelectorAll('[data-distance]')).map((e) =>
      e.textContent?.trim(),
    );
    expect(distances).toEqual(['À 1.2 km de vous', 'À 8.5 km de vous']);
    vi.unstubAllGlobals();
  });
});
