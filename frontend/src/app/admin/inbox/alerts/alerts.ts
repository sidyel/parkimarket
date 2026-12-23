import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminAlert, AdminAlertsService } from '../../../api';
import { errorMessage } from '../../../core/errors/error-message';
import { problemCode } from '../../../core/errors/problem';
import { Button } from '../../../shared/ui/button/button';
import { DisputeFile } from '../../disputes/dispute-file';

const DISPUTED = 'CASH_PAYMENT_DISPUTED';
const CASH_CHOICES = ['DEBLOQUER_COMMISSION', 'ANNULER_COMMISSION'];
/** Achats contestés : débloquer les fonds vers l'établissement, ou rembourser le client (en tout ou en partie). */
const PURCHASE_CHOICES: Record<string, string[]> = {
  PURCHASE_DISPUTED: ['LIBERER', 'REMBOURSER'],
  PURCHASE_DESIST_CONTESTED: ['LIBERER', 'REMBOURSER'],
  /** 8.4 : absence contestée par le client ; le motif est obligatoire. */
  RENTAL_NO_SHOW_CONTESTED: ['ABSENCE_CONFIRMEE', 'ABSENCE_ANNULEE'],
  /** 9.6 : location restée confirmée après sa fin prévue ; le motif est obligatoire. */
  RENTAL_UNFINISHED: ['LOCATION_TENUE', 'LOCATION_NON_TENUE'],
};
/** F-ADM-40 : litige de location ; un montant est obligatoire pour un remboursement partiel et une retenue. */
const RENTAL = 'RENTAL_DISPUTE';
const RENTAL_CHOICES = ['REMBOURSEMENT_TOTAL', 'REMBOURSEMENT_PARTIEL', 'RETENUE_CAUTION', 'REJET'];
const RENTAL_WITH_AMOUNT = ['REMBOURSEMENT_PARTIEL', 'RETENUE_CAUTION'];
const REFUND = 'REMBOURSER';
const PAGE_SIZE = 20;

/**
 * F-ADM-02, 8.4 : les alertes à traiter et celles déjà traitées. Une alerte se traite avec une note ; un paiement
 * direct contesté demande en plus de débloquer ou d'annuler la commission.
 */
@Component({
  selector: 'pm-admin-alerts',
  imports: [Button, DatePipe, DisputeFile, RouterLink, TranslatePipe],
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
  protected readonly amount = signal('');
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
    return alert.type === DISPUTED || alert.type === RENTAL || alert.type in PURCHASE_CHOICES;
  }

  protected choices(alert: AdminAlert): string[] {
    return alert.type === RENTAL ? RENTAL_CHOICES : (PURCHASE_CHOICES[alert.type] ?? CASH_CHOICES);
  }

  protected asksAmount(alert: AdminAlert): boolean {
    if (alert.type === RENTAL) {
      return RENTAL_WITH_AMOUNT.includes(this.decision() ?? '');
    }
    return alert.type in PURCHASE_CHOICES && this.decision() === REFUND;
  }

  protected open(alert: AdminAlert): void {
    this.failure.set(null);
    this.note.set('');
    this.decision.set(null);
    this.amount.set('');
    this.handling.set(alert.id);
  }

  protected close(): void {
    this.failure.set(null);
    this.handling.set(null);
  }

  protected ready(alert: AdminAlert): boolean {
    const amount = this.amount().trim();
    return (
      this.note().trim() !== '' &&
      (!this.needsDecision(alert) || !!this.decision()) &&
      (!this.asksAmount(alert) ||
        (amount === '' && alert.type !== RENTAL) ||
        (Number.isInteger(+amount) && +amount > 0 && amount !== ''))
    );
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
        amount: this.asksAmount(alert) && this.amount().trim() ? Number(this.amount()) : undefined,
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
