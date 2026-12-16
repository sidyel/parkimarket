import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminRefundsService, ManualRefundResult } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Button } from '../../shared/ui/button/button';

/** F-ADM-36 : remboursement manuel, total ou partiel. Le motif est obligatoire et journalisé (SEC-08). */
@Component({
  selector: 'pm-admin-refunds',
  imports: [Button, FcfaPipe, FormsModule, RouterLink, TranslatePipe],
  template: `
    <div class="bal">
      <a routerLink="/admin/finances">{{ 'adminFinances.back' | translate }}</a>
      <h1 class="heading-1">{{ 'adminFinances.refundTitle' | translate }}</h1>
      <form class="bal__form" (ngSubmit)="refund()">
        <div class="pm-field">
          <label class="pm-field__label" for="ref-reference">{{
            'adminFinances.paymentRef' | translate
          }}</label>
          <input
            id="ref-reference"
            class="pm-input"
            name="reference"
            required
            [ngModel]="reference()"
            (ngModelChange)="reference.set($event)"
          />
        </div>
        <div class="pm-field">
          <label class="pm-field__label" for="ref-amount">{{
            'adminFinances.refundAmount' | translate
          }}</label>
          <input
            id="ref-amount"
            class="pm-input"
            name="amount"
            type="number"
            min="1"
            [ngModel]="amount()"
            (ngModelChange)="amount.set($event)"
          />
          <span class="pm-field__hint">{{ 'adminFinances.refundAmountHint' | translate }}</span>
        </div>
        <div class="pm-field">
          <label class="pm-field__label" for="ref-reason">{{
            'adminFinances.reason' | translate
          }}</label>
          <input
            id="ref-reason"
            class="pm-input"
            name="reason"
            required
            [ngModel]="reason()"
            (ngModelChange)="reason.set($event)"
          />
        </div>
        <button
          pmButton
          variant="accent"
          type="submit"
          [disabled]="busy() || !reference() || reason().trim().length < 3"
        >
          {{ 'adminFinances.refundDo' | translate }}
        </button>
      </form>
      @if (error(); as message) {
        <p class="bal__error" role="alert">{{ message }}</p>
      }
      @if (result(); as r) {
        <p [class]="r.succeeded ? 'bal__ok' : 'bal__error'" role="status">
          {{
            (r.succeeded ? 'adminFinances.refundDone' : 'adminFinances.refundPending')
              | translate: { amount: r.refundedTotal | fcfa }
          }}
        </p>
      }
    </div>
  `,
  styleUrl: './finances.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminRefunds {
  private readonly api = inject(AdminRefundsService);
  private readonly translate = inject(TranslateService);

  protected readonly reference = signal('');
  protected readonly amount = signal<number | null>(null);
  protected readonly reason = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly result = signal<ManualRefundResult | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('adminFinances.metaTitle'));
  }

  protected refund(): void {
    this.error.set(null);
    this.result.set(null);
    this.busy.set(true);
    this.api
      .refundPayment(this.reference().trim(), {
        amount: this.amount() || undefined,
        reason: this.reason().trim(),
      })
      .subscribe({
        next: (result) => {
          this.busy.set(false);
          this.result.set(result);
        },
        error: (failure) => {
          this.busy.set(false);
          const code = problemCode(failure);
          const own = `adminFinances.errors.${code}`;
          this.error.set(
            this.translate.instant(own) !== own
              ? this.translate.instant(own)
              : errorMessage(this.translate, code),
          );
        },
      });
  }
}
