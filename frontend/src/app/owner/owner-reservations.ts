import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  OwnerReservationsService,
  OwnerStatementsService,
  OwnerVehiclesService,
  ReservationSummary,
  Vehicle,
} from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { downloadCsv, toCsv } from '../shared/csv/csv';
import { FcfaPipe } from '../shared/pipes/fcfa.pipe';
import { Badge } from '../shared/ui/badge/badge';
import { Button } from '../shared/ui/button/button';
import { OwnerExtension } from './owner-extension';
import { ReservationInspections } from '../client/inspections/reservation-inspections';
import { ReservationReturnFees } from '../client/inspections/reservation-return-fees';
import { ReservationDisputes } from '../client/disputes/reservation-disputes';
import { CounterIdentity } from './counter-identity';
import { OwnerContext } from './owner-context';
import { saveFile } from '../shared/utils/save-file';
import { OwnerPlanning } from './owner-planning';
import { Deadlines } from '../shared/ui/deadlines/deadlines';

type Action =
  | 'accept'
  | 'refuse'
  | 'cash'
  | 'handover'
  | 'return'
  | 'noShow'
  | 'cancel'
  | 'depositReceived'
  | 'depositReturned';
type Mode = `${ReservationSummary['paymentMode']}`;

/**
 * F-PRO-30 à F-PRO-34, F-PRO-61 : les réservations de l'établissement et leurs actions. Le serveur refuse
 * toute transition absente de 9.6 ; l'écran n'affiche que celles qui ont un sens pour le statut.
 */
@Component({
  selector: 'pm-owner-reservations',
  imports: [
    Badge,
    Button,
    CounterIdentity,
    DatePipe,
    Deadlines,
    FcfaPipe,
    FormsModule,
    OwnerPlanning,
    OwnerExtension,
    ReservationInspections,
    ReservationReturnFees,
    ReservationDisputes,
    RouterLink,
    TranslatePipe,
  ],
  templateUrl: './owner-reservations.html',
  styleUrl: './owner-reservations.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerReservations {
  private readonly api = inject(OwnerReservationsService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  protected readonly context = inject(OwnerContext);
  private readonly vehiclesApi = inject(OwnerVehiclesService);
  private readonly documents = inject(OwnerStatementsService);
  private readonly params = toSignal(inject(ActivatedRoute).queryParamMap);
  /** Une seule réservation, quand on arrive du planning, du tableau de bord ou d'un conflit de maintenance. */
  protected readonly reference = () => this.params()?.get('reference') ?? '';

  protected readonly view = signal<'list' | 'planning'>('list');
  protected readonly items = signal<ReservationSummary[] | null>(null);
  protected readonly vehicles = signal<Vehicle[]>([]);
  protected readonly filter = signal('');
  protected readonly vehicle = signal('');
  protected readonly mode = signal<Mode | ''>('');
  protected readonly from = signal('');
  protected readonly to = signal('');
  private request = 0;
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  /** Réservation dont on saisit les espèces reçues, ou dont on confirme l'annulation. */
  protected readonly cashFor = signal<string | null>(null);
  protected readonly inspectionFor = signal<string | null>(null);
  protected readonly cancelFor = signal<string | null>(null);
  /** Réservation dont on regarde l'identité du client. */
  protected readonly identityFor = signal<string | null>(null);
  protected readonly amount = signal<number | null>(null);
  /** F-PRO-34 : jour de l'encaissement, aujourd'hui par défaut. Dakar est en UTC (RG-02). */
  protected readonly cashDate = signal('');

  constructor() {
    inject(Title).setTitle(this.translate.instant('ownerReservations.metaTitle'));
    effect(() => this.load());
    effect((onCleanup) => {
      const parkingId = this.context.selectedId();
      // Le véhicule choisi appartient à l'établissement précédent.
      this.vehicle.set('');
      this.vehicles.set([]);
      if (!parkingId) {
        return;
      }
      const call = this.vehiclesApi
        .listVehicles(parkingId)
        .subscribe({ next: (list) => this.vehicles.set(list), error: () => this.vehicles.set([]) });
      onCleanup(() => call.unsubscribe());
    });
  }

  protected load(): void {
    const parkingId = this.context.selectedId();
    if (!parkingId) {
      return;
    }
    const reference = this.reference();
    const status = this.filter() || undefined;
    const vehicle = this.vehicle() || undefined;
    const mode = this.mode() || undefined;
    const from = this.from() || undefined;
    const to = this.to() || undefined;
    const mine = ++this.request;
    const call = reference
      ? this.api.listParkingReservations(
          parkingId,
          undefined,
          undefined,
          undefined,
          undefined,
          undefined,
          reference,
        )
      : this.api.listParkingReservations(parkingId, status as never, vehicle, mode, from, to);
    call.subscribe({
      next: (list) => {
        if (mine === this.request) {
          this.items.set(list);
        }
      },
      error: (failure) => this.fail(failure),
    });
  }

  protected actions(item: ReservationSummary): Action[] {
    const list = this.statusActions(item);
    // 8.2 : la caution est notée par l'établissement ; elle n'entre jamais dans la commission.
    if (
      item.depositAmount > 0 &&
      item.depositStatus === 'NON_PERCUE' &&
      (item.status === 'CONFIRMEE' || item.status === 'EN_COURS')
    ) {
      list.splice(list.includes('handover') ? list.indexOf('handover') : 0, 0, 'depositReceived');
    }
    if (item.depositStatus === 'PERCUE' && item.status === 'TERMINEE') {
      list.push('depositReturned');
    }
    return list;
  }

  private statusActions(item: ReservationSummary): Action[] {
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
      case 'EN_LITIGE':
        // F-CLI-54 : le retour se saisit même pendant un litige ; les fonds restent bloqués.
        return ['return'];
      case 'TERMINEE':
        return item.cashAwaited ? ['cash'] : [];
      default:
        return [];
    }
  }

  protected today(): string {
    return new Date().toISOString().slice(0, 10);
  }

  protected dayOf(instant: string): string {
    return instant.slice(0, 10);
  }

  /** F-PRO-34 : le reçu en PDF. */
  protected receipt(item: ReservationSummary): void {
    this.error.set(null);
    this.documents.downloadReservationReceipt(item.id).subscribe({
      next: (pdf) => saveFile(pdf, `recu-${item.reference}.pdf`),
      error: () => this.error.set(this.translate.instant('reservations.receiptError')),
    });
  }

  protected run(item: ReservationSummary, action: Action): void {
    this.error.set(null);
    this.notice.set(null);
    if (action === 'cash' && this.cashFor() !== item.id) {
      this.cashFor.set(item.id);
      this.amount.set(item.totalAmount - item.onlineAmount);
      this.cashDate.set(this.today());
      return;
    }
    if (action === 'handover') {
      // F-PRO-32 : la remise passe par l'état des lieux de départ.
      void this.router.navigate(['/espace/reservations', item.id, 'remise'], {
        queryParams:
          item.depositAmount > 0 && item.depositStatus === 'NON_PERCUE'
            ? { caution: item.depositAmount }
            : {},
      });
      return;
    }
    if (action === 'return') {
      // F-PRO-33 : le retour passe par l'état des lieux de retour et le calcul des frais.
      void this.router.navigate(['/espace/reservations', item.id, 'retour'], {
        queryParams: item.depositStatus === 'PERCUE' ? { caution: 'PERCUE' } : {},
      });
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
      depositReceived: () => this.api.markDepositReceived(item.id),
      depositReturned: () => this.api.markDepositReturned(item.id),
      noShow: () => this.api.markNoShow(item.id),
      cancel: () => this.api.cancelReservationAsOwner(item.id, {}),
      cash: () =>
        this.api.markCashReceived(item.id, {
          amount: this.amount() ?? 0,
          date: this.cashDate() || undefined,
        }),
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
