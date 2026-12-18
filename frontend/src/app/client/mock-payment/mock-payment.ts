import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { DevPaymentsService, SimulatePaymentRequestOutcomeEnum } from '../../api';
import { Button } from '../../shared/ui/button/button';

/**
 * Faux agrégateur, seulement en développement et en test (8.6) : choisir le résultat du paiement. En
 * production, l'adresse de paiement est celle de l'agrégateur et cette page n'est jamais atteinte.
 */
@Component({
  selector: 'pm-mock-payment',
  imports: [Button, TranslatePipe],
  template: `
    <div class="pm-container" style="padding-block: var(--space-8); max-width: 480px">
      <h1 class="heading-1">{{ 'reservations.mock.title' | translate }}</h1>
      <p>{{ 'reservations.mock.text' | translate }}</p>
      @if (failed()) {
        <p role="alert">{{ 'errors.generic' | translate }}</p>
      }
      <div style="display: grid; gap: var(--space-2)">
        <button pmButton variant="primary" block type="button" (click)="finish(outcomes.Success)">
          {{ 'reservations.mock.success' | translate }}
        </button>
        <button pmButton variant="secondary" block type="button" (click)="finish(outcomes.Failure)">
          {{ 'reservations.mock.failure' | translate }}
        </button>
      </div>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MockPayment {
  private readonly api = inject(DevPaymentsService);
  private readonly router = inject(Router);
  private readonly reference = inject(ActivatedRoute).snapshot.paramMap.get('reference') ?? '';
  protected readonly failed = signal(false);
  protected readonly outcomes = SimulatePaymentRequestOutcomeEnum;

  protected finish(outcome: SimulatePaymentRequestOutcomeEnum): void {
    this.api.simulatePayment(this.reference, { outcome }).subscribe({
      next: () => {
        const back = sessionStorage.getItem('pm.payment.return');
        sessionStorage.removeItem('pm.payment.return');
        void this.router.navigateByUrl(back ?? '/mes-reservations');
      },
      error: () => this.failed.set(true),
    });
  }
}
