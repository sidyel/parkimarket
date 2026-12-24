import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  OwnerReservationsService,
  ReservationExtension,
  ReservationExtensionStatusEnum,
} from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { FcfaPipe } from '../shared/pipes/fcfa.pipe';
import { Button } from '../shared/ui/button/button';

/**
 * F-CLI-27 : l'établissement répond à une demande de prolongation. Rien ne s'affiche sans demande ; à l'acceptation le
 * calendrier est contrôlé de nouveau, et un véhicule pris entre-temps est signalé.
 */
@Component({
  selector: 'pm-owner-extension',
  imports: [Button, DatePipe, FcfaPipe, TranslatePipe],
  template: `
    @if (extension(); as e) {
      <section class="extension" data-owner-extension [attr.data-extension-status]="e.status">
        <h3 class="extension__title">{{ 'extension.owner.title' | translate }}</h3>
        <p>
          {{
            'extension.owner.detail'
              | translate
                : {
                    end: (e.newEnd | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar'),
                    amount: e.supplement | fcfa,
                    commission: e.commission | fcfa,
                  }
          }}
        </p>
        @if (e.status === pending) {
          <p>{{ (e.online ? 'extension.owner.online' : 'extension.owner.direct') | translate }}</p>
          <p>
            {{
              'extension.owner.answerBy'
                | translate: { date: (e.answerBy | date: 'dd/MM HH:mm' : 'Africa/Dakar') }
            }}
          </p>
          <div class="extension__actions">
            <button
              pmButton
              variant="primary"
              type="button"
              data-extension-accept
              [disabled]="busy()"
              (click)="answer(true)"
            >
              {{ 'extension.owner.accept' | translate }}
            </button>
            <button
              pmButton
              variant="secondary"
              type="button"
              data-extension-refuse
              [disabled]="busy()"
              (click)="answer(false)"
            >
              {{ 'extension.owner.refuse' | translate }}
            </button>
          </div>
        } @else {
          <p>
            {{
              'extension.status.' + e.status
                | translate
                  : {
                      end: (e.newEnd | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar'),
                      answerBy: (e.answerBy | date: 'dd/MM HH:mm' : 'Africa/Dakar'),
                      amount: e.supplement | fcfa,
                    }
            }}
          </p>
        }
        @if (error(); as message) {
          <p class="extension__error" role="alert">{{ message }}</p>
        }
      </section>
    }
  `,
  styles: `
    .extension {
      display: grid;
      gap: var(--space-2);
      padding: var(--space-3);
      border: 1px solid var(--line-strong);
      border-radius: var(--radius-lg);
      background: var(--surface-raised);
    }

    .extension p,
    .extension__title {
      margin: 0;
    }

    .extension__title {
      font-weight: 600;
    }

    .extension__actions {
      display: flex;
      flex-wrap: wrap;
      gap: var(--space-2);
    }

    .extension__error {
      color: var(--danger);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerExtension {
  private readonly api = inject(OwnerReservationsService);
  private readonly translate = inject(TranslateService);

  readonly reservationId = input.required<string>();

  protected readonly pending = ReservationExtensionStatusEnum.Demandee;
  protected readonly extension = signal<ReservationExtension | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    effect(() => {
      this.api.getReservationExtension(this.reservationId()).subscribe({
        next: (extension) => this.extension.set(extension),
        // 404 : aucune demande pour cette réservation.
        error: () => this.extension.set(null),
      });
    });
  }

  protected answer(accept: boolean): void {
    this.error.set(null);
    this.busy.set(true);
    const call = accept
      ? this.api.acceptExtension(this.reservationId())
      : this.api.refuseExtension(this.reservationId());
    call.subscribe({
      next: (extension) => {
        this.busy.set(false);
        this.extension.set(extension);
      },
      error: (failure: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(this.translate, problemCode(failure)));
      },
    });
  }
}
