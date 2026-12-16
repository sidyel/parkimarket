import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerReservationsService, ReservationSummary } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { downloadCsv, toCsv } from '../shared/csv/csv';
import { FcfaPipe } from '../shared/pipes/fcfa.pipe';
import { Badge } from '../shared/ui/badge/badge';
import { Button } from '../shared/ui/button/button';
import { CounterIdentity } from './counter-identity';
import { OwnerContext } from './owner-context';

type Action = 'accept' | 'refuse' | 'cash' | 'handover' | 'return' | 'noShow' | 'cancel';

/**
 * F-PRO-30 à F-PRO-34, F-PRO-61 : les réservations de l'établissement et leurs actions. Le serveur refuse
 * toute transition absente de 9.6 ; l'écran n'affiche que celles qui ont un sens pour le statut.
 */
@Component({
  selector: 'pm-owner-reservations',
  imports: [Badge, Button, CounterIdentity, DatePipe, FcfaPipe, FormsModule, TranslatePipe],
  templateUrl: './owner-reservations.html',
  styleUrl: './owner-reservations.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerReservations {
  private readonly api = inject(OwnerReservationsService);
  private readonly translate = inject(TranslateService);
  private readonly context = inject(OwnerContext);

  protected readonly items = signal<ReservationSummary[] | null>(null);
  protected readonly filter = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  /** Réservation dont on saisit les espèces reçues, ou dont on confirme l'annulation. */
  protected readonly cashFor = signal<string | null>(null);
  protected readonly cancelFor = signal<string | null>(null);
  /** Réservation dont on regarde l'identité du client. */
  protected readonly identityFor = signal<string | null>(null);
  protected readonly amount = signal<number | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('ownerReservations.metaTitle'));
    effect(() => {
      this.filter();
      this.context.selectedId();
      this.load();
    });
  }

  protected load(): void {
    const parkingId = this.context.selectedId();
    if (!parkingId) {
      return;
    }
    const status = this.filter() || undefined;
    this.api
      .listParkingReservations(parkingId, status as never)
      .subscribe({ next: (list) => this.items.set(list), error: (failure) => this.fail(failure) });
  }

  protected actions(item: ReservationSummary): Action[] {
    switch (item.status) {
      case 'EN_ATTENTE_CONFIRMATION':
        return ['accept', 'refuse'];
      case 'CONFIRMEE':
        return item.paymentMode === 'EN_LIGNE'
          ? ['handover', 'noShow', 'cancel']
          : ['cash', 'handover', 'noShow', 'cancel'];
      case 'EN_COURS':
        return item.paymentMode === 'EN_LIGNE' ? ['return'] : ['cash', 'return'];
      case 'EN_ATTENTE_PAIEMENT':
        return ['cancel'];
      default:
        return [];
    }
  }

  protected run(item: ReservationSummary, action: Action): void {
    this.error.set(null);
    this.notice.set(null);
    if (action === 'cash' && this.cashFor() !== item.id) {
      this.cashFor.set(item.id);
      this.amount.set(item.totalAmount - item.onlineAmount);
      return;
    }
    if (action === 'cancel' && this.cancelFor() !== item.id) {
      this.cancelFor.set(item.id);
      return;
    }
    const call = {
      accept: () => this.api.acceptReservation(item.id),
      refuse: () => this.api.refuseReservation(item.id),
      handover: () => this.api.markVehicleHandedOver(item.id),
      return: () => this.api.markVehicleReturned(item.id),
      noShow: () => this.api.markNoShow(item.id),
      cancel: () => this.api.cancelReservationAsOwner(item.id, {}),
      cash: () => this.api.markCashReceived(item.id, { amount: this.amount() ?? 0 }),
    }[action]();
    this.busy.set(true);
    call.subscribe({
      next: () => {
        this.busy.set(false);
        this.cashFor.set(null);
        this.cancelFor.set(null);
        this.notice.set(this.translate.instant(`ownerReservations.done.${action}`));
        this.load();
      },
      error: (failure) => this.fail(failure),
    });
  }

  protected stop(): void {
    this.cashFor.set(null);
    this.cancelFor.set(null);
  }

  /** F-PRO-61 : relevé des réservations affichées, pour le comptable. */
  protected exportCsv(): void {
    const labels = (key: string) => this.translate.instant(`ownerReservations.csv.${key}`);
    const status = (value: string) => this.translate.instant(`reservations.status.${value}`);
    const zone = (value: string) =>
      new Date(value).toLocaleString('fr-FR', { timeZone: 'Africa/Dakar' });
    downloadCsv(
      'reservations.csv',
      toCsv(
        ['reference', 'listing', 'client', 'start', 'end', 'mode', 'total', 'online', 'status'].map(
          labels,
        ),
        (this.items() ?? []).map((item) => [
          item.reference,
          item.listingTitle,
          item.clientName ?? '',
          zone(item.start),
          zone(item.end),
          item.paymentMode,
          item.totalAmount,
          item.onlineAmount,
          status(item.status),
        ]),
      ),
    );
  }

  protected tone(status: string): 'verified' | 'pending' | 'danger' | 'neutral' {
    if (['CONFIRMEE', 'EN_COURS', 'TERMINEE'].includes(status)) {
      return 'verified';
    }
    if (status.startsWith('EN_ATTENTE')) {
      return 'pending';
    }
    return status === 'EN_LITIGE' ? 'danger' : 'neutral';
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    const code = problemCode(failure);
    const own = `ownerReservations.errors.${code}`;
    this.error.set(
      this.translate.instant(own) !== own
        ? this.translate.instant(own)
        : errorMessage(this.translate, code),
    );
  }
}
