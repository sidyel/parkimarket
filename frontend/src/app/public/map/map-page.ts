import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  afterNextRender,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { MapData, PublicMapService } from '../../api';
import { Button } from '../../shared/ui/button/button';

/**
 * F-CLI-13 : les établissements sur une carte (Leaflet, tuiles Geoapify) et « autour de moi ».
 * Sans clé de carte (réglage `map.api_key`), un message remplace la carte et aucune tuile n'est demandée.
 */
@Component({
  selector: 'pm-map-page',
  imports: [Button, RouterLink, TranslatePipe],
  templateUrl: './map-page.html',
  styleUrl: './map-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MapPage {
  private readonly api = inject(PublicMapService);
  private readonly translate = inject(TranslateService);
  private readonly canvas = viewChild<ElementRef<HTMLElement>>('canvas');

  protected readonly data = signal<MapData | null>(null);
  protected readonly nearMeFailed = signal(false);
  private map: import('leaflet').Map | null = null;
  private leaflet: typeof import('leaflet') | null = null;

  constructor() {
    inject(Title).setTitle(this.translate.instant('map.metaTitle'));
    afterNextRender(() => {
      this.api.getMap().subscribe((data) => {
        this.data.set(data);
        if (data.enabled) {
          void this.draw(data);
        }
      });
    });
  }

  protected nearMe(): void {
    this.nearMeFailed.set(false);
    navigator.geolocation.getCurrentPosition(
      (position) => this.map?.setView([position.coords.latitude, position.coords.longitude], 14),
      () => this.nearMeFailed.set(true),
    );
  }

  private async draw(data: MapData): Promise<void> {
    // Leaflet touche à `window` : il n'est chargé que dans le navigateur, une fois la page affichée.
    const L = (this.leaflet = await import('leaflet'));
    const element = this.canvas()?.nativeElement;
    if (!element || !data.tileUrl) {
      return;
    }
    this.map = L.map(element).setView([data.centerLat ?? 14.7167, data.centerLng ?? -17.4677], 12);
    L.tileLayer(data.tileUrl, { attribution: data.attribution ?? '', maxZoom: 19 }).addTo(this.map);
    // La couleur vient des variables de la charte, pas du code.
    const terracotta = getComputedStyle(element).getPropertyValue('--terracotta').trim();
    for (const point of data.points) {
      const marker = L.circleMarker([point.latitude, point.longitude], {
        radius: 9,
        color: terracotta,
        fillColor: terracotta,
        fillOpacity: 0.85,
      }).addTo(this.map);
      const link = document.createElement('a');
      link.href = `/etablissement/${point.slug}`;
      link.textContent = point.name;
      marker.bindPopup(link);
    }
  }
}
