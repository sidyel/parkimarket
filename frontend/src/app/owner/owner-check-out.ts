import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerCheckOutService, ReturnFeesPreview } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { reduceImage } from '../shared/files/reduce-image';
import { FcfaPipe } from '../shared/pipes/fcfa.pipe';
import { Button } from '../shared/ui/button/button';

type Settlement = 'CAUTION' | 'ESPECES' | 'EN_LIGNE';

/**
 * F-PRO-33, RG-15 à RG-17 : « Véhicule rendu » avec l'état des lieux de retour. Obligatoires : kilométrage et
 * carburant. Les frais sont calculés et montrés avant de valider ; le règlement par défaut est la caution s'il y en a
 * une, sinon les espèces. Mobile d'abord (ENF-04).
 */
@Component({
  selector: 'pm-owner-check-out',
  imports: [Button, FcfaPipe, FormsModule, RouterLink, TranslatePipe],
  template: `
    <section class="ov" aria-labelledby="checkout-title">
      <a routerLink="/espace/reservations">{{ 'checkOut.back' | translate }}</a>
      <h1 id="checkout-title" class="heading-1">{{ 'checkOut.title' | translate }}</h1>
      <p class="ov__muted">{{ 'checkOut.intro' | translate }}</p>

      <form class="ov__card ov__form" (ngSubmit)="send()" data-check-out>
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
            (change)="refresh()"
          />
        </label>
        <label class="ov__field">
          <span>{{ 'checkIn.fuel' | translate }}</span>
          <select
            class="pm-input"
            name="fuel"
            required
            data-fuel
            [(ngModel)]="fuel"
            (change)="refresh()"
          >
            <option [ngValue]="null" disabled>{{ 'checkIn.fuelChoose' | translate }}</option>
            @for (level of levels; track level) {
              <option [ngValue]="level">{{ 'checkIn.fuelLevel' | translate: { n: level } }}</option>
            }
          </select>
        </label>
        <label class="ov__field">
          <span>{{ 'checkOut.damagesAmount' | translate }}</span>
          <input
            class="pm-input"
            type="number"
            inputmode="numeric"
            min="0"
            name="damagesAmount"
            data-damages-amount
            [(ngModel)]="damagesAmount"
            (change)="refresh()"
          />
        </label>
        <label class="ov__field">
          <span>{{ 'checkIn.damages' | translate }}</span>
          <textarea class="pm-input" rows="2" name="damages" [(ngModel)]="damages"></textarea>
        </label>
        <div class="ov__field">
          <span>{{ 'checkOut.photos' | translate }}</span>
          <input
            class="pm-input"
            type="file"
            accept="image/*"
            capture="environment"
            multiple
            data-photos
            [attr.aria-label]="'checkOut.photos' | translate"
            (change)="add($event)"
          />
          <span class="ov__muted" data-photo-count>{{
            'checkIn.photoCount' | translate: { n: photos().length }
          }}</span>
        </div>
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

        @if (preview(); as fees) {
          <div class="ov__card" data-preview>
            <h2 class="heading-3">{{ 'checkOut.fees' | translate }}</h2>
            @if (fees.total === 0) {
              <p>{{ 'returnFees.none' | translate }}</p>
            } @else {
              <dl class="co__lines">
                @if (fees.lateFee > 0) {
                  <div>
                    <dt>{{ 'returnFees.late' | translate: { minutes: fees.lateMinutes } }}</dt>
                    <dd>{{ fees.lateFee | fcfa }}</dd>
                  </div>
                }
                @if (fees.kmFee > 0) {
                  <div>
                    <dt>{{ 'returnFees.km' | translate: { km: fees.extraKm } }}</dt>
                    <dd>{{ fees.kmFee | fcfa }}</dd>
                  </div>
                }
                @if (fees.fuelFee > 0) {
                  <div>
                    <dt>{{ 'returnFees.fuel' | translate: { n: fees.fuelGap } }}</dt>
                    <dd>{{ fees.fuelFee | fcfa }}</dd>
                  </div>
                }
                @if (fees.damagesFee > 0) {
                  <div>
                    <dt>{{ 'returnFees.damages' | translate }}</dt>
                    <dd>{{ fees.damagesFee | fcfa }}</dd>
                  </div>
                }
                <div class="co__total">
                  <dt>{{ 'returnFees.total' | translate }}</dt>
                  <dd>{{ fees.total | fcfa }}</dd>
                </div>
              </dl>
              <fieldset class="co__settle">
                <legend>{{ 'checkOut.settlement' | translate }}</legend>
                @for (option of options(); track option) {
                  <label>
                    <input
                      type="radio"
                      name="settlement"
                      [attr.data-settlement]="option"
                      [value]="option"
                      [checked]="settlement() === option"
                      (change)="settlement.set(option)"
                    />
                    <span>{{ 'checkOut.settle.' + option | translate }}</span>
                  </label>
                }
              </fieldset>
            }
          </div>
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
            {{ 'checkOut.submit' | translate }}
          </button>
        </div>
      </form>
    </section>
  `,
  styles: `
    .co__lines {
      display: grid;
      gap: var(--space-2);
      margin: 0;
    }

    .co__lines div {
      display: flex;
      justify-content: space-between;
      gap: var(--space-3);
    }

    .co__lines dd {
      margin: 0;
      font-variant-numeric: tabular-nums;
    }

    .co__total {
      font-weight: 600;
    }

    .co__settle {
      display: grid;
      gap: var(--space-2);
      margin: 0;
      padding: 0;
      border: 0;
    }

    .co__settle label {
      display: flex;
      align-items: center;
      gap: var(--space-2);
      min-height: 44px;
    }
  `,
  styleUrl: './owner-overview.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerCheckOut {
  private readonly api = inject(OwnerCheckOutService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute).snapshot;
  private readonly id = this.route.paramMap.get('id') ?? '';
  /** La caution a été reçue : elle peut servir à régler les frais (8.2). */
  private readonly depositHeld = this.route.queryParamMap.get('caution') === 'PERCUE';

  protected readonly levels = [0, 1, 2, 3, 4, 5, 6, 7, 8];
  protected mileage: number | null = null;
  protected fuel: number | null = null;
  protected damagesAmount: number | null = null;
  protected damages = '';
  protected notes = '';
  protected readonly photos = signal<File[]>([]);
  protected readonly preview = signal<ReturnFeesPreview | null>(null);
  private latestPreview = 0;
  protected readonly settlement = signal<Settlement>(this.depositHeld ? 'CAUTION' : 'ESPECES');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly ready = computed(() => this.preview() !== null);
  protected readonly options = computed<Settlement[]>(() =>
    this.depositHeld ? ['CAUTION', 'ESPECES', 'EN_LIGNE'] : ['ESPECES', 'EN_LIGNE'],
  );

  constructor() {
    inject(Title).setTitle(this.translate.instant('checkOut.metaTitle'));
  }

  protected async add(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const chosen = Array.from(input.files ?? []);
    input.value = '';
    const reduced = await Promise.all(chosen.map((file) => reduceImage(file)));
    this.photos.update((current) => [...current, ...reduced]);
  }

  /** Calcule les frais dès que kilométrage et carburant sont connus. */
  protected refresh(): void {
    if (this.mileage === null || this.fuel === null) {
      this.preview.set(null);
      return;
    }
    this.error.set(null);
    // Une réponse plus ancienne ne doit jamais remplacer l'aperçu d'une saisie plus récente.
    const call = ++this.latestPreview;
    this.api
      .previewReturnFees(this.id, this.mileage, this.fuel, this.damagesAmount ?? 0)
      .subscribe({
        next: (fees) => {
          if (call === this.latestPreview) {
            this.preview.set(fees);
          }
        },
        error: (failure: unknown) => {
          if (call === this.latestPreview) {
            this.preview.set(null);
            this.error.set(this.message(failure));
          }
        },
      });
  }

  protected send(): void {
    if (!this.ready() || this.busy() || this.mileage === null || this.fuel === null) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    const total = this.preview()?.total ?? 0;
    this.api
      .checkOutReservation(
        this.id,
        this.mileage,
        this.fuel,
        this.notes.trim() || undefined,
        this.damages
          .split('\n')
          .map((line) => line.trim())
          .filter(Boolean),
        this.damagesAmount ?? undefined,
        total > 0 ? this.settlement() : undefined,
        this.photos(),
      )
      .subscribe({
        next: () => void this.router.navigate(['/espace/reservations']),
        error: (failure: unknown) => {
          this.busy.set(false);
          this.error.set(this.message(failure));
        },
      });
  }

  private message(failure: unknown): string {
    const code = problemCode(failure);
    const own = `ownerReservations.errors.${code}`;
    return this.translate.instant(own) !== own
      ? this.translate.instant(own)
      : errorMessage(this.translate, code);
  }
}
