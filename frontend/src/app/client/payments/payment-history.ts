import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  MePaymentHistoryService,
  MeReceiptsService,
  PaymentHistory as History,
  PaymentHistoryLine,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Button } from '../../shared/ui/button/button';
import { saveFile } from '../../shared/utils/save-file';

type Group = keyof History;

/** F-CLI-50 : les paiements, remboursements et cautions du client, avec les reçus. */
@Component({
  selector: 'pm-payment-history',
  imports: [Button, DatePipe, FcfaPipe, RouterLink, TranslatePipe],
  template: `
    <div class="pay pm-container">
      <a routerLink="/mon-compte">{{ 'paymentHistory.back' | translate }}</a>
      <h1 class="heading-1">{{ 'paymentHistory.title' | translate }}</h1>
      @if (error(); as message) {
        <p class="pay__error" role="alert">{{ message }}</p>
      }
      @if (data(); as history) {
        @for (group of groups; track group) {
          <section [attr.data-history]="group">
            <h2 class="heading-2">{{ 'paymentHistory.' + group | translate }}</h2>
            @if (history[group].length === 0) {
              <p class="pay__muted">{{ 'paymentHistory.none.' + group | translate }}</p>
            }
            <ul class="pay__list">
              @for (line of history[group]; track $index) {
                <li class="pay__item">
                  <div class="pay__head">
                    <strong>{{ line.amount | fcfa }}</strong>
                    @if (line.date) {
                      <span class="pay__muted">{{
                        line.date | date: 'dd/MM/yyyy' : 'Africa/Dakar'
                      }}</span>
                    }
                  </div>
                  <span class="pay__muted">
                    @if (line.channel) {
                      {{ 'paymentHistory.channel.' + line.channel | translate }} ·
                    }
                    {{ 'paymentHistory.status.' + line.status | translate }}
                  </span>
                  @if (line.kind === 'VENTE') {
                    <a routerLink="/mes-achats" data-sale-line>{{ line.reservationReference }}</a>
                  } @else {
                    <a [routerLink]="['/mes-reservations', line.reservationId]">{{
                      line.reservationReference
                    }}</a>
                  }
                  @if (group === 'payments' && line.kind !== 'VENTE') {
                    <div>
                      <button
                        pmButton
                        variant="secondary"
                        size="sm"
                        type="button"
                        (click)="receipt(line)"
                      >
                        {{ 'reservations.receipt' | translate }}
                      </button>
                    </div>
                  }
                </li>
              }
            </ul>
          </section>
        }
      } @else if (!error()) {
        <p role="status">{{ 'establishments.loading' | translate }}</p>
      }
    </div>
  `,
  styles: `
    .pay {
      display: grid;
      gap: var(--space-4);
      padding-block: var(--space-6);
      max-width: 640px;
    }

    .pay section {
      display: grid;
      gap: var(--space-2);
    }

    .pay h1,
    .pay h2,
    .pay p {
      margin: 0;
    }

    .pay__muted {
      color: var(--ink-muted);
    }

    .pay__error {
      padding: var(--space-3) var(--space-4);
      border-radius: var(--radius-md);
      background: var(--danger-soft);
      color: var(--danger);
    }

    .pay__list {
      display: grid;
      gap: var(--space-2);
      margin: 0;
      padding: 0;
      list-style: none;
    }

    .pay__item {
      display: grid;
      gap: var(--space-2);
      padding: var(--space-4);
      border: 1px solid var(--line);
      border-radius: var(--radius-lg);
      background: var(--surface-raised);
    }

    .pay__head {
      display: flex;
      justify-content: space-between;
      gap: var(--space-2);
      font-variant-numeric: tabular-nums;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PaymentHistoryPage {
  private readonly api = inject(MePaymentHistoryService);
  private readonly receipts = inject(MeReceiptsService);
  private readonly translate = inject(TranslateService);

  protected readonly groups: readonly Group[] = ['payments', 'refunds', 'deposits'];
  protected readonly data = signal<History | null>(null);
  protected readonly error = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('paymentHistory.metaTitle'));
    this.api.getMyPaymentHistory().subscribe({
      next: (found) => this.data.set(found),
      error: (failure: unknown) =>
        this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }

  protected receipt(line: PaymentHistoryLine): void {
    this.error.set(null);
    this.receipts.downloadMyReceipt(line.reservationId).subscribe({
      next: (pdf) => saveFile(pdf, `recu-${line.reservationReference}.pdf`),
      error: () => this.error.set(this.translate.instant('reservations.receiptError')),
    });
  }
}
