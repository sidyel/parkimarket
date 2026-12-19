import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  InitiatePaymentRequestChannelEnum,
  InitiatePaymentRequestTransactionTypeEnum,
  MePaymentsService,
  MeInspectionsService,
  OwnerCheckOutService,
  ReturnFees,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';

/**
 * F-PRO-33, RG-15 à RG-17 : le détail des frais du retour. Le client peut payer en ligne ceux qui l'attendent ; les
 * dégâts sont indiqués à part (sans commission).
 */
@Component({
  selector: 'pm-reservation-return-fees',
  imports: [Badge, Button, FcfaPipe, TranslatePipe],
  template: `
    @if (fees(); as fee) {
      <section class="fees" data-return-fees>
        <div class="fees__head">
          <h2 class="heading-2">{{ 'returnFees.title' | translate }}</h2>
          @if (fee.status === 'A_PAYER') {
            <pm-badge variant="pending" data-to-pay>{{ 'returnFees.toPay' | translate }}</pm-badge>
          } @else if (fee.total > 0) {
            <pm-badge variant="verified">{{ 'returnFees.settled' | translate }}</pm-badge>
          }
        </div>
        @if (fee.total === 0) {
          <p>{{ 'returnFees.none' | translate }}</p>
        } @else {
          <dl class="fees__lines">
            @if (fee.lateFee > 0) {
              <div>
                <dt>{{ 'returnFees.late' | translate: { minutes: fee.lateMinutes } }}</dt>
                <dd>{{ fee.lateFee | fcfa }}</dd>
              </div>
            }
            @if (fee.kmFee > 0) {
              <div>
                <dt>{{ 'returnFees.km' | translate: { km: fee.extraKm } }}</dt>
                <dd>{{ fee.kmFee | fcfa }}</dd>
              </div>
            }
            @if (fee.fuelFee > 0) {
              <div>
                <dt>{{ 'returnFees.fuel' | translate: { n: fee.fuelGap } }}</dt>
                <dd>{{ fee.fuelFee | fcfa }}</dd>
              </div>
            }
            @if (fee.damagesFee > 0) {
              <div>
                <dt>{{ 'returnFees.damages' | translate }}</dt>
                <dd>{{ fee.damagesFee | fcfa }}</dd>
              </div>
            }
            <div class="fees__total">
              <dt>{{ 'returnFees.total' | translate }}</dt>
              <dd>{{ fee.total | fcfa }}</dd>
            </div>
          </dl>
          @if (fee.settlement === 'CAUTION') {
            <p class="fees__muted">
              {{ 'returnFees.withheld' | translate: { amount: (fee.withheld | fcfa) } }}
            </p>
          }
          @if (!staff() && fee.status === 'A_PAYER') {
            <button
              pmButton
              variant="primary"
              type="button"
              data-pay-fees
              [disabled]="busy()"
              (click)="pay(fee)"
            >
              {{ 'returnFees.pay' | translate: { amount: (fee.total | fcfa) } }}
            </button>
          }
        }
        @if (error(); as message) {
          <p class="fees__error" role="alert">{{ message }}</p>
        }
      </section>
    }
  `,
  styles: `
    .fees {
      display: grid;
      gap: var(--space-3);
      padding: var(--space-4);
      border: 1px solid var(--line);
      border-radius: var(--radius-lg);
      background: var(--surface-raised);
    }

    .fees__head {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: var(--space-2);
    }

    .fees h2,
    .fees p,
    .fees dl {
      margin: 0;
    }

    .fees__lines {
      display: grid;
      gap: var(--space-2);
    }

    .fees__lines div {
      display: flex;
      justify-content: space-between;
      gap: var(--space-3);
    }

    .fees__lines dd {
      margin: 0;
      font-variant-numeric: tabular-nums;
    }

    .fees__total {
      font-weight: 600;
    }

    .fees__muted {
      color: var(--ink-muted);
    }

    .fees__error {
      color: var(--danger);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReservationReturnFees {
  readonly reservationId = input.required<string>();
  /** Côté établissement : lecture seule. */
  readonly staff = input(false);

  private readonly mine = inject(MeInspectionsService);
  private readonly owner = inject(OwnerCheckOutService);
  private readonly payments = inject(MePaymentsService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly key = crypto.randomUUID();

  protected readonly fees = signal<ReturnFees | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    effect(() => {
      const id = this.reservationId();
      const staff = this.staff();
      untracked(() => {
        const list = staff
          ? this.owner.listReservationReturnFees(id)
          : this.mine.listMyReservationReturnFees(id);
        list.subscribe({
          next: (found) => this.fees.set(found[0] ?? null),
          error: () => this.fees.set(null),
        });
      });
    });
  }

  /** Les frais se paient comme une réservation : même clé tant que la page reste ouverte (SEC-07). */
  protected pay(fee: ReturnFees): void {
    this.error.set(null);
    this.busy.set(true);
    this.payments
      .initiatePayment(this.key, {
        reservationId: fee.id,
        transactionType: InitiatePaymentRequestTransactionTypeEnum.Frais,
        channel: InitiatePaymentRequestChannelEnum.Wave,
      })
      .subscribe({
        next: (payment) => {
          this.busy.set(false);
          const url = payment.checkoutUrl;
          if (url?.startsWith('/')) {
            void this.router.navigateByUrl(url);
          } else if (url) {
            window.location.assign(url);
          }
        },
        error: (failure: unknown) => {
          this.busy.set(false);
          this.error.set(errorMessage(this.translate, problemCode(failure)));
        },
      });
  }
}
