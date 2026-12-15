import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { ImageSet } from '../../api';

/** Galerie (F-CLI-14) : on fait défiler au doigt ; compteur comme sur la maquette mobile. */
@Component({
  selector: 'pm-gallery',
  imports: [TranslatePipe],
  template: `
    <div
      class="gallery"
      tabindex="0"
      [attr.aria-label]="'listing.photos' | translate"
      (scroll)="track($event)"
    >
      @for (photo of photos(); track photo.src) {
        <img
          width="800"
          height="600"
          [src]="photo.src"
          [srcset]="photo.srcset"
          sizes="(max-width: 900px) 100vw, 800px"
          [attr.loading]="$first ? 'eager' : 'lazy'"
          [attr.fetchpriority]="$first ? 'high' : null"
          [alt]="alt() + ' – ' + ($index + 1)"
        />
      }
    </div>
    @if (photos().length > 1) {
      <span class="gallery__count">{{ current() + 1 }} / {{ photos().length }}</span>
    }
  `,
  styles: `
    :host {
      position: relative;
      display: block;
    }

    .gallery {
      display: flex;
      gap: var(--space-2);
      overflow-x: auto;
      scroll-snap-type: x mandatory;
      border-radius: var(--radius-lg);
      background: var(--surface-sand);
    }

    img {
      flex: 0 0 100%;
      width: 100%;
      height: auto;
      aspect-ratio: 4 / 3;
      object-fit: cover;
      scroll-snap-align: start;
    }

    @media (min-width: 900px) {
      img {
        flex-basis: 62%;
      }
    }

    .gallery__count {
      position: absolute;
      right: var(--space-3);
      bottom: var(--space-3);
      padding: var(--space-1) var(--space-3);
      border-radius: var(--radius-pill);
      background: var(--night);
      color: var(--night-ink);
      font-size: 13px;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Gallery {
  readonly photos = input.required<readonly ImageSet[]>();
  readonly alt = input.required<string>();

  protected readonly current = signal(0);

  protected track(event: Event): void {
    const strip = event.target as HTMLElement;
    const width = strip.firstElementChild?.clientWidth || 1;
    this.current.set(Math.min(this.photos().length - 1, Math.round(strip.scrollLeft / width)));
  }
}
