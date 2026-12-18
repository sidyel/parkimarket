import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { PublicMapService } from '../../api';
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
});
