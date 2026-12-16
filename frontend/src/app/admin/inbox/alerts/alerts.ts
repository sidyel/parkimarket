import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminAlert, AdminAlertsService } from '../../../api';
import { errorMessage } from '../../../core/errors/error-message';
import { problemCode } from '../../../core/errors/problem';
import { Button } from '../../../shared/ui/button/button';

const DISPUTED = 'CASH_PAYMENT_DISPUTED';
const PAGE_SIZE = 20;

/**
 * F-ADM-02, 8.4 : les alertes à traiter et celles déjà traitées. Une alerte se traite avec une note ; un paiement
 * direct contesté demande en plus de débloquer ou d'annuler la commission.
 */
@Component({
  selector: 'pm-admin-alerts',
  imports: [Button, DatePipe, RouterLink, TranslatePipe],
  templateUrl: './alerts.html',
  styleUrl: './alerts.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminAlerts {
  private readonly api = inject(AdminAlertsService);
  private readonly translate = inject(TranslateService);

  protected readonly resolved = signal(false);
  protected readonly items = signal<AdminAlert[] | null>(null);
  protected readonly total = signal(0);
  protected readonly failure = signal<string | null>(null);
  protected readonly handling = signal<string | null>(null);
  protected readonly note = signal('');
  protected readonly decision = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly decisions = ['DEBLOQUER_COMMISSION', 'ANNULER_COMMISSION'];
  private page = 1;
  private request = 0;

  constructor() {
    this.load();
  }

  protected show(resolved: boolean): void {
    this.resolved.set(resolved);
    this.items.set(null);
    this.close();
    this.load();
  }

  protected more(): void {
    this.load(this.page + 1);
  }

  private load(page = 1): void {
    const request = ++this.request;
    this.api.listAdminAlerts(page, PAGE_SIZE, this.resolved()).subscribe({
      next: (result) => {
        if (request !== this.request) {
          return;
        }
        this.page = page;
        this.total.set(result.totalElements ?? 0);
        const content = result.content ?? [];
        this.items.set(page === 1 ? content : [...(this.items() ?? []), ...content]);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  protected needsDecision(alert: AdminAlert): boolean {
    return alert.type === DISPUTED;
  }

  protected open(alert: AdminAlert): void {
    this.failure.set(null);
    this.note.set('');
    this.decision.set(null);
    this.handling.set(alert.id);
  }

  protected close(): void {
    this.failure.set(null);
    this.handling.set(null);
  }

  protected ready(alert: AdminAlert): boolean {
    return this.note().trim() !== '' && (!this.needsDecision(alert) || !!this.decision());
  }

  protected submit(alert: AdminAlert): void {
    if (!this.ready(alert) || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.failure.set(null);
    this.api
      .handleAdminAlert(alert.id, {
        note: this.note().trim(),
        decision: this.needsDecision(alert) ? (this.decision() ?? undefined) : undefined,
      })
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.handling.set(null);
          this.load();
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  protected value(event: Event): string {
    return (event.target as HTMLTextAreaElement).value;
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
