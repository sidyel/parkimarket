import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CashConfirmation, MeCashPaymentsService, MeReservationsService } from '../../../api';
import { errorMessage } from '../../../core/errors/error-message';
import { problemCode } from '../../../core/errors/problem';
import { FcfaPipe } from '../../../shared/pipes/fcfa.pipe';
import { Button } from '../../../shared/ui/button/button';

/**
 * 8.4, étape 5 : « Avez-vous bien payé X FCFA ? », sur la page de la réservation et dans la notification. Rien ne
 * s'affiche s'il n'y a pas d'encaissement en attente de réponse.
 */
@Component({
  selector: 'pm-cash-question',
  imports: [Button, FcfaPipe, TranslatePipe],
  template: `
    @if (answered(); as answer) {
      <p class="cash cash__done" role="status">
        {{ (answer === 'yes' ? 'cashQuestion.thanksYes' : 'cashQuestion.thanksNo') | translate }}
      </p>
    } @else if (question(); as q) {
      <section class="cash" [attr.aria-label]="'cashQuestion.label' | translate">
        <p class="cash__title">
          {{ 'cashQuestion.title' | translate: { amount: q.amount | fcfa } }}
        </p>
        <p class="cash__hint">{{ 'cashQuestion.hint' | translate }}</p>
        <div class="cash__actions">
          <button
            pmButton
            variant="primary"
            type="button"
            [disabled]="busy()"
            (click)="answer(true)"
          >
            {{ 'cashQuestion.yes' | translate }}
          </button>
          <button
            pmButton
            variant="secondary"
            type="button"
            [disabled]="busy()"
            (click)="answer(false)"
          >
            {{ 'cashQuestion.no' | translate }}
          </button>
        </div>
        @if (error(); as message) {
          <p class="cash__error" role="alert">{{ message }}</p>
        }
      </section>
    }
  `,
  styles: `
    .cash {
      display: grid;
      gap: var(--space-3);
      margin: 0;
      padding: var(--space-4);
      border: 1px solid var(--line-strong);
      border-radius: var(--radius-lg);
      background: var(--surface-raised);
    }

    .cash p {
      margin: 0;
    }

    .cash__title {
      font-weight: 600;
    }

    .cash__hint {
      color: var(--ink-muted);
    }

    .cash__actions {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: var(--space-2);
    }

    .cash__error {
      color: var(--danger);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CashQuestion {
  readonly reservationId = input.required<string>();

  private readonly reservations = inject(MeReservationsService);
  private readonly payments = inject(MeCashPaymentsService);
  private readonly translate = inject(TranslateService);

  protected readonly question = signal<CashConfirmation | null>(null);
  protected readonly answered = signal<'yes' | 'no' | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    effect((onCleanup) => {
      const request = this.reservations.getMyReservation(this.reservationId()).subscribe({
        next: (reservation) => this.question.set(reservation.cashConfirmation ?? null),
        error: () => this.question.set(null),
      });
      onCleanup(() => request.unsubscribe());
    });
  }

  protected answer(paid: boolean): void {
    const question = this.question();
    if (!question || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.payments.confirmCashPayment(question.reference, { paid }).subscribe({
      next: () => {
        this.busy.set(false);
        this.answered.set(paid ? 'yes' : 'no');
      },
      error: (failure) => {
        this.busy.set(false);
        this.error.set(errorMessage(this.translate, problemCode(failure)));
      },
    });
  }
}
