import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  CancellationQuote,
  InitiatePaymentRequestChannelEnum,
  MePaymentsService,
  MeReservationsService,
  Reservation,
  ReservationDeadlines,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Tracking } from '../../core/tracking/tracking';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';
import { ReservationReturnFees } from '../inspections/reservation-return-fees';
import { ReservationQr } from './reservation-qr';
import { ReservationDisputes } from '../disputes/reservation-disputes';
import { ReservationInspections } from '../inspections/reservation-inspections';
import { CashQuestion } from './cash-question/cash-question';
import { ReservationExtensionPanel } from './extension/reservation-extension';
import { IdentityDocuments } from '../identity/identity-documents';

/**
 * F-CLI-24 à F-CLI-27 : suivi d'une réservation, paiement en ligne, annulation avec ce qu'on récupère
 * (9.3, RG-20 à RG-22). Un seul bouton terracotta : payer tant que le paiement est attendu.
 */
import { Deadlines } from '../../shared/ui/deadlines/deadlines';

import { MeReceiptsService } from '../../api';
import { ReviewForm } from '../../shared/review-form';
import { saveFile } from '../../shared/utils/save-file';

@Component({
  selector: 'pm-reservation-detail',
  imports: [
    Deadlines,
    IdentityDocuments,
    Badge,
    Button,
    CashQuestion,
    DatePipe,
    FcfaPipe,
    ReservationExtensionPanel,
    ReservationInspections,
    ReservationReturnFees,
    ReservationDisputes,
    ReservationQr,
    ReviewForm,
    RouterLink,
    TranslatePipe,
  ],
  templateUrl: './reservation-detail.html',
  styleUrl: './reservations.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReservationDetail {
  private readonly receipts = inject(MeReceiptsService);

  private readonly reservations = inject(MeReservationsService);
  private readonly payments = inject(MePaymentsService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly tracking = inject(Tracking);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';

  protected readonly reservation = signal<Reservation | null>(null);
  protected readonly missing = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly channel = signal<InitiatePaymentRequestChannelEnum>(
    InitiatePaymentRequestChannelEnum.Wave,
  );
  protected readonly channels = Object.values(InitiatePaymentRequestChannelEnum).filter(
    (value) => value !== InitiatePaymentRequestChannelEnum.Especes,
  );
  protected readonly quote = signal<CancellationQuote | null>(null);
  protected readonly cancelling = signal(false);
  protected readonly contested = signal(false);
  private readonly key = crypto.randomUUID();

  protected readonly awaitingPayment = computed(
    () => this.reservation()?.status === 'EN_ATTENTE_PAIEMENT',
  );
  /** 9.6 : la fin prévue est passée sans remise ni absence : le client ne peut plus annuler lui-même. */
  protected readonly ended = computed(() => {
    const r = this.reservation();
    return r?.status === 'CONFIRMEE' && new Date(r.end) < new Date();
  });
  protected readonly cancellable = computed(
    () =>
      ['EN_ATTENTE_PAIEMENT', 'EN_ATTENTE_CONFIRMATION', 'CONFIRMEE'].includes(
        this.reservation()?.status ?? '',
      ) && !this.ended(),
  );

  constructor() {
    inject(Title).setTitle(this.translate.instant('reservations.detailTitle'));
    this.load();
  }

  private load(): void {
    this.reservations.getMyReservation(this.id).subscribe({
      next: (reservation) => {
        this.reservation.set(reservation);
        this.trackPurchase(reservation);
      },
      error: () => this.missing.set(true),
    });
  }

  /**
   * MKT-02, MKT-11 : `purchase` à la confirmation, une fois par réservation. L'identifiant est celui que l'API
   * Conversions utilise côté serveur, pour que Meta élimine le doublon.
   */
  private trackPurchase(reservation: Reservation): void {
    if (!['CONFIRMEE', 'EN_COURS', 'TERMINEE'].includes(reservation.status)) {
      return;
    }
    const key = `pm.purchase.${reservation.id}`;
    if (localStorage.getItem(key)) {
      return;
    }
    localStorage.setItem(key, '1');
    this.tracking.event(
      'purchase',
      { transaction_id: reservation.reference, currency: 'XOF', value: reservation.totalAmount },
      `purchase-${reservation.id}`,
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

  /** F-CLI-24 : même clé tant que la page reste ouverte, un double clic ne crée qu'un paiement (SEC-07). */
  protected pay(): void {
    this.error.set(null);
    this.busy.set(true);
    this.payments
      .initiatePayment(this.key, { reservationId: this.id, channel: this.channel() })
      .subscribe({
        next: (payment) => {
          this.busy.set(false);
          const url = payment.checkoutUrl;
          if (!url) {
            this.load();
          } else if (url.startsWith('/')) {
            void this.router.navigateByUrl(url);
          } else {
            window.location.assign(url);
          }
        },
        error: (failure) => this.fail(failure),
      });
  }

  protected askCancel(): void {
    this.error.set(null);
    this.reservations.getCancellationQuote(this.id).subscribe({
      next: (quote) => {
        this.quote.set(quote);
        this.cancelling.set(true);
      },
      error: (failure) => this.fail(failure),
    });
  }

  protected keep(): void {
    this.cancelling.set(false);
  }

  protected confirmCancel(): void {
    this.busy.set(true);
    this.reservations.cancelMyReservation(this.id, {}).subscribe({
      next: (reservation) => {
        this.reservation.set(reservation);
        this.cancelling.set(false);
        this.busy.set(false);
      },
      error: (failure) => this.fail(failure),
    });
  }

  /** 8.4 : le client conteste son absence avant l'heure limite ; les fonds gardés restent bloqués. */
  protected contestNoShow(): void {
    this.busy.set(true);
    this.error.set(null);
    this.reservations.contestMyNoShow(this.id).subscribe({
      next: (reservation) => {
        this.reservation.set(reservation);
        this.contested.set(true);
        this.busy.set(false);
      },
      error: (failure) => this.fail(failure),
    });
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    const code = problemCode(failure);
    const own = `reservations.errors.${code}`;
    this.error.set(
      this.translate.instant(own) !== own
        ? this.translate.instant(own)
        : errorMessage(this.translate, code),
    );
  }

  /** Le délai de réponse sur un paiement direct ne concerne plus le client dès qu'il a répondu. */
  protected clientDeadlines(r: { deadlines?: ReservationDeadlines; cashConfirmation?: unknown }) {
    return r.cashConfirmation ? r.deadlines : { ...r.deadlines, clientConfirmation: undefined };
  }

  /** F-CLI-24 : le reçu en PDF. */
  protected receipt(r: { id: string; reference: string }): void {
    this.error.set(null);
    this.receipts.downloadMyReceipt(r.id).subscribe({
      next: (pdf) => saveFile(pdf, `recu-${r.reference}.pdf`),
      error: () => this.error.set(this.translate.instant('reservations.receiptError')),
    });
  }
}
