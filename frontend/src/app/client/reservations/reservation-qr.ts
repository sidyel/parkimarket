import { HttpClient } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  OnDestroy,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { DomSanitizer, SafeUrl } from '@angular/platform-browser';
import { TranslatePipe } from '@ngx-translate/core';

/**
 * F-CLI-43 : le QR code de la location, à présenter à l'établissement. L'image est privée : elle se charge avec la
 * session du client, jamais par une adresse publique.
 */
@Component({
  selector: 'pm-reservation-qr',
  imports: [TranslatePipe],
  template: `
    @if (image(); as src) {
      <section class="qr" data-qr>
        <h2 class="heading-2">{{ 'qr.title' | translate }}</h2>
        <img [src]="src" width="240" height="240" [alt]="'qr.alt' | translate" />
        <p class="qr__hint">{{ 'qr.hint' | translate }}</p>
      </section>
    }
  `,
  styles: `
    .qr {
      display: grid;
      justify-items: center;
      gap: var(--space-2);
      padding: var(--space-4);
      border: 1px solid var(--line);
      border-radius: var(--radius-lg);
      background: var(--surface-raised);
    }

    .qr h2,
    .qr p {
      margin: 0;
    }

    .qr__hint {
      color: var(--ink-muted);
      text-align: center;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReservationQr implements OnDestroy {
  readonly reservationId = input.required<string>();
  /** `reservations` pour une location, `spot-bookings` pour une place de parking. */
  readonly kind = input<'reservations' | 'spot-bookings'>('reservations');

  private readonly http = inject(HttpClient);
  private readonly sanitizer = inject(DomSanitizer);
  protected readonly image = signal<SafeUrl | null>(null);
  private url: string | null = null;

  constructor() {
    effect(() => {
      const id = this.reservationId();
      untracked(() =>
        this.http.get(`/api/v1/me/${this.kind()}/${id}/qr`, { responseType: 'blob' }).subscribe({
          next: (blob) => {
            this.release();
            this.url = URL.createObjectURL(blob);
            this.image.set(this.sanitizer.bypassSecurityTrustUrl(this.url));
          },
          error: () => this.image.set(null),
        }),
      );
    });
  }

  ngOnDestroy(): void {
    this.release();
  }

  private release(): void {
    if (this.url) {
      URL.revokeObjectURL(this.url);
      this.url = null;
    }
  }
}
