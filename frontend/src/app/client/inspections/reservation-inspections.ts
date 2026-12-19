import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { of, switchMap } from 'rxjs';
import { reduceImage } from '../../shared/files/reduce-image';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  Inspection,
  MeInspectionsService,
  OwnerInspectionsService,
  SignatureCodeRequestTypeEnum,
  SignInspectionRequestTypeEnum,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';

/**
 * F-CLI-28 : le client consulte le constat de départ (photos, kilométrage, carburant, dommages) et le signe avec une
 * case à cocher et un code reçu par SMS. Sans signature, un badge « Non signé » : rien n'est bloqué.
 */
@Component({
  selector: 'pm-reservation-inspections',
  imports: [Badge, Button, DatePipe, TranslatePipe],
  template: `
    @for (item of items(); track item.id) {
      <section class="insp" [attr.data-inspection]="item.type">
        <div class="insp__head">
          <h2 class="heading-2">{{ 'inspection.title.' + item.type | translate }}</h2>
          @if (item.signedAt) {
            <pm-badge variant="verified" data-signed>{{
              'inspection.signedOn'
                | translate: { date: (item.signedAt | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar') }
            }}</pm-badge>
          } @else {
            <pm-badge variant="pending" data-unsigned>{{
              'inspection.unsigned' | translate
            }}</pm-badge>
          }
        </div>
        <p class="insp__meta">
          {{ item.performedAt | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }} ·
          {{ 'inspection.mileage' | translate: { km: item.mileage } }} ·
          {{ 'inspection.fuel' | translate: { n: item.fuelLevel } }}
        </p>
        @if (item.damages.length) {
          <ul class="insp__damages">
            @for (damage of item.damages; track $index) {
              <li>{{ damage }}</li>
            }
          </ul>
        }
        @if (item.notes) {
          <p>{{ item.notes }}</p>
        }
        <ul class="insp__photos">
          @for (photo of item.photos; track $index) {
            <li>
              <img
                [src]="photo.src"
                [attr.srcset]="photo.srcset"
                sizes="(max-width: 600px) 45vw, 200px"
                [alt]="'inspection.photoAlt' | translate: { n: $index + 1 }"
                loading="lazy"
              />
            </li>
          }
        </ul>

        @if (item.clientComment || item.clientPhotos.length) {
          <div class="insp__client" data-client-side>
            <h3 class="heading-3">{{ 'inspection.clientSide' | translate }}</h3>
            @if (item.clientComment) {
              <p>{{ item.clientComment }}</p>
            }
            <ul class="insp__photos">
              @for (photo of item.clientPhotos; track $index) {
                <li>
                  <img
                    [src]="photo.src"
                    [attr.srcset]="photo.srcset"
                    sizes="(max-width: 600px) 45vw, 200px"
                    [alt]="'inspection.clientPhotoAlt' | translate: { n: $index + 1 }"
                    loading="lazy"
                  />
                </li>
              }
            </ul>
          </div>
        }

        @if (item.signable && !staff()) {
          <form class="insp__sign" (submit)="$event.preventDefault(); sign(item)" data-sign>
            <p>{{ 'inspection.signHelp' | translate }}</p>
            <button
              pmButton
              variant="secondary"
              type="button"
              data-ask-code
              [disabled]="busy()"
              (click)="askCode(item)"
            >
              {{ 'inspection.askCode' | translate }}
            </button>
            @if (codeSent()) {
              <label class="insp__field">
                <span>{{ 'inspection.comment' | translate }}</span>
                <textarea
                  class="pm-input"
                  rows="2"
                  maxlength="1000"
                  data-comment
                  [value]="comment()"
                  (input)="comment.set($any($event.target).value)"
                ></textarea>
              </label>
              <label class="insp__field">
                <span>{{ 'inspection.ownPhotos' | translate }}</span>
                <input
                  class="pm-input"
                  type="file"
                  accept="image/*"
                  multiple
                  data-own-photos
                  (change)="pick($event)"
                />
              </label>
              <label class="insp__check">
                <input
                  type="checkbox"
                  name="accepted"
                  data-accepted
                  [checked]="accepted()"
                  (change)="accepted.set($any($event.target).checked)"
                />
                <span>{{ 'inspection.accept' | translate }}</span>
              </label>
              <input
                class="pm-input"
                name="code"
                inputmode="numeric"
                autocomplete="one-time-code"
                data-code
                [attr.aria-label]="'inspection.code' | translate"
                [placeholder]="'inspection.code' | translate"
                [value]="code()"
                (input)="code.set($any($event.target).value)"
              />
              <button
                pmButton
                variant="primary"
                type="submit"
                data-sign-submit
                [disabled]="busy() || !accepted() || !code().trim()"
              >
                {{ 'inspection.sign' | translate }}
              </button>
            }
          </form>
        }
      </section>
    }
    @if (error(); as message) {
      <p class="insp__error" role="alert">{{ message }}</p>
    }
  `,
  styles: `
    .insp {
      display: grid;
      gap: var(--space-3);
      padding: var(--space-4);
      border: 1px solid var(--line);
      border-radius: var(--radius-lg);
      background: var(--surface-raised);
    }

    .insp__head {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: var(--space-2);
    }

    .insp h2,
    .insp p {
      margin: 0;
    }

    .insp__meta {
      color: var(--ink-muted);
    }

    .insp__damages {
      margin: 0;
      padding-left: var(--space-5);
    }

    .insp__photos {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(min(120px, 45%), 1fr));
      gap: var(--space-2);
      margin: 0;
      padding: 0;
      list-style: none;
    }

    .insp__photos img {
      display: block;
      width: 100%;
      aspect-ratio: 4 / 3;
      object-fit: cover;
      border-radius: var(--radius-md);
    }

    .insp__sign {
      display: grid;
      gap: var(--space-3);
      max-width: 360px;
    }

    .insp__field {
      display: grid;
      gap: var(--space-1);
    }

    .insp__client {
      display: grid;
      gap: var(--space-2);
      padding: var(--space-3);
      border-radius: var(--radius-md);
      background: var(--surface-sunken, var(--surface));
    }

    .insp__check {
      display: flex;
      align-items: flex-start;
      gap: var(--space-2);
    }

    .insp__error {
      color: var(--danger);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReservationInspections {
  readonly reservationId = input.required<string>();
  /** Côté établissement : lecture seule, sans signature. */
  readonly staff = input(false);

  private readonly api = inject(MeInspectionsService);
  private readonly ownerApi = inject(OwnerInspectionsService);
  private readonly translate = inject(TranslateService);

  protected readonly items = signal<Inspection[]>([]);
  protected readonly busy = signal(false);
  protected readonly codeSent = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly accepted = signal(false);
  protected readonly code = signal('');
  protected readonly comment = signal('');
  private readonly own = signal<File[]>([]);

  constructor() {
    effect(() => {
      this.reservationId();
      this.staff();
      untracked(() => this.load());
    });
  }

  private load(): void {
    const list = this.staff()
      ? this.ownerApi.listReservationInspections(this.reservationId())
      : this.api.listMyReservationInspections(this.reservationId());
    list.subscribe({
      next: (list) => this.items.set(list),
      error: () => this.items.set([]),
    });
  }

  protected askCode(item: Inspection): void {
    this.error.set(null);
    this.busy.set(true);
    this.api
      .requestInspectionSignatureCode(this.reservationId(), {
        type: item.type as unknown as SignatureCodeRequestTypeEnum,
      })
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.codeSent.set(true);
        },
        error: (failure: unknown) => this.fail(failure),
      });
  }

  protected async pick(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const chosen = Array.from(input.files ?? []);
    this.own.set(await Promise.all(chosen.map((file) => reduceImage(file))));
  }

  protected sign(item: Inspection): void {
    if (!this.accepted() || !this.code().trim() || this.busy()) {
      return;
    }
    this.error.set(null);
    this.busy.set(true);
    // Les photos du client partent d'abord, puis la signature avec le commentaire éventuel.
    const photos = this.own();
    const upload = photos.length
      ? this.api.addInspectionClientPhotos(this.reservationId(), item.type, photos)
      : of([]);
    upload
      .pipe(
        switchMap(() =>
          this.api.signInspection(this.reservationId(), {
            type: item.type as unknown as SignInspectionRequestTypeEnum,
            accepted: this.accepted(),
            code: this.code().trim(),
            comment: this.comment().trim() || undefined,
          }),
        ),
      )
      .subscribe({
        next: (list) => {
          this.busy.set(false);
          this.codeSent.set(false);
          this.code.set('');
          this.comment.set('');
          this.own.set([]);
          this.accepted.set(false);
          this.items.set(list);
        },
        error: (failure: unknown) => this.fail(failure),
      });
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    this.error.set(errorMessage(this.translate, problemCode(failure)));
  }
}
