import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerInspectionsService } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { reduceImage } from '../shared/files/reduce-image';
import { Button } from '../shared/ui/button/button';

/** F-PRO-32 : photos minimales demandées au départ ; le serveur applique le réglage `inspection.min_photos`. */
const MIN_PHOTOS = 6;

/**
 * F-PRO-32 : « Véhicule remis » avec l'état des lieux de départ, pensé pour le téléphone (ENF-04). Obligatoires :
 * 6 photos, kilométrage et carburant (RG-16, RG-17). Remarques et dommages sont facultatifs ; le client signe ensuite
 * depuis son téléphone, sans que cela bloque la location.
 */
@Component({
  selector: 'pm-owner-check-in',
  imports: [Button, FormsModule, RouterLink, TranslatePipe],
  template: `
    <section class="ov" aria-labelledby="checkin-title">
      <a routerLink="/espace/reservations">{{ 'checkIn.back' | translate }}</a>
      <h1 id="checkin-title" class="heading-1">{{ 'checkIn.title' | translate }}</h1>
      <p class="ov__muted">{{ 'checkIn.intro' | translate }}</p>

      <form class="ov__card ov__form" (ngSubmit)="send()" data-check-in>
        <label class="ov__field">
          <span>{{ 'checkIn.mileage' | translate }}</span>
          <input
            class="pm-input"
            type="number"
            inputmode="numeric"
            min="0"
            name="mileage"
            required
            data-mileage
            [(ngModel)]="mileage"
          />
        </label>
        <label class="ov__field">
          <span>{{ 'checkIn.fuel' | translate }}</span>
          <select class="pm-input" name="fuel" required data-fuel [(ngModel)]="fuel">
            <option [ngValue]="null" disabled>{{ 'checkIn.fuelChoose' | translate }}</option>
            @for (level of levels; track level) {
              <option [ngValue]="level">{{ 'checkIn.fuelLevel' | translate: { n: level } }}</option>
            }
          </select>
        </label>
        <div class="ov__field">
          <span>{{ 'checkIn.photos' | translate: { min: minPhotos } }}</span>
          <input
            class="pm-input"
            type="file"
            accept="image/*"
            capture="environment"
            multiple
            data-photos
            [attr.aria-label]="'checkIn.photos' | translate: { min: minPhotos }"
            (change)="add($event)"
          />
          <span class="ov__muted" data-photo-count>{{
            'checkIn.photoCount' | translate: { n: photos().length }
          }}</span>
        </div>
        <label class="ov__field">
          <span>{{ 'checkIn.damages' | translate }}</span>
          <textarea
            class="pm-input"
            rows="2"
            name="damages"
            [placeholder]="'checkIn.damagesHint' | translate"
            [(ngModel)]="damages"
          ></textarea>
        </label>
        <label class="ov__field">
          <span>{{ 'checkIn.notes' | translate }}</span>
          <textarea
            class="pm-input"
            rows="2"
            name="notes"
            maxlength="1000"
            [(ngModel)]="notes"
          ></textarea>
        </label>
        @if (hasDeposit()) {
          <label class="ov__row">
            <input
              type="checkbox"
              name="depositReceived"
              data-deposit-received
              [(ngModel)]="depositReceived"
            />
            <span>{{ 'checkIn.depositReceived' | translate }}</span>
          </label>
        }
        @if (error(); as message) {
          <p class="ov__error" role="alert">{{ message }}</p>
        }
        <div class="ov__row">
          <button
            pmButton
            variant="primary"
            type="submit"
            data-submit
            [disabled]="!ready() || busy()"
          >
            {{ 'checkIn.submit' | translate }}
          </button>
        </div>
      </form>
    </section>
  `,
  styleUrl: './owner-overview.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerCheckIn {
  private readonly api = inject(OwnerInspectionsService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute).snapshot;
  private readonly id = this.route.paramMap.get('id') ?? '';
  /** La caution à noter, connue de la liste des réservations (8.2) ; rien à noter sans caution. */
  protected readonly hasDeposit = () => Number(this.route.queryParamMap.get('caution') ?? 0) > 0;

  protected readonly minPhotos = MIN_PHOTOS;
  protected readonly levels = [0, 1, 2, 3, 4, 5, 6, 7, 8];
  protected mileage: number | null = null;
  protected fuel: number | null = null;
  protected damages = '';
  protected notes = '';
  protected depositReceived = false;
  protected readonly photos = signal<File[]>([]);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly ready = computed(() => this.photos().length >= MIN_PHOTOS);

  constructor() {
    inject(Title).setTitle(this.translate.instant('checkIn.metaTitle'));
  }

  protected async add(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const chosen = Array.from(input.files ?? []);
    input.value = '';
    // Réduites dans le navigateur avant l'envoi (ENF-03) : le serveur contrôle et réduit de toute façon (SEC-06).
    const reduced = await Promise.all(chosen.map((file) => reduceImage(file)));
    this.photos.update((current) => [...current, ...reduced]);
  }

  protected send(): void {
    if (!this.ready() || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.api
      .checkInReservation(
        this.id,
        this.mileage ?? undefined,
        this.fuel ?? undefined,
        this.notes.trim() || undefined,
        this.damages
          .split('\n')
          .map((line) => line.trim())
          .filter(Boolean),
        this.depositReceived || undefined,
        this.photos(),
      )
      .subscribe({
        next: () => void this.router.navigate(['/espace/reservations']),
        error: (failure: unknown) => {
          this.busy.set(false);
          const code = problemCode(failure);
          const own = `ownerReservations.errors.${code}`;
          this.error.set(
            this.translate.instant(own) !== own
              ? this.translate.instant(own)
              : errorMessage(this.translate, code),
          );
        },
      });
  }
}
