import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import {
  InitiatePaymentRequestChannelEnum,
  InitiatePaymentRequestTransactionTypeEnum,
  MePaymentsService,
  MeSpotBookingsService,
  PublicSpotsService,
  SpotBooking,
  SpotCancellationQuote,
  SpotCancellationTerms,
  SpotSubscription,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { ReservationQr } from '../reservations/reservation-qr';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';

const REFRESH_MS = 5000;
const MAX_REFRESHES = 12;

/** F-CLI-41, F-CLI-42 : mes réservations de places et mes abonnements mensuels. */
@Component({
  selector: 'pm-my-spots',
  imports: [Badge, Button, DatePipe, FcfaPipe, ReservationQr, TranslatePipe],
  styleUrl: '../reservations/reservations.scss',
  templateUrl: './my-spots.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MySpots {
  private readonly api = inject(MeSpotBookingsService);
  private readonly paymentApi = inject(MePaymentsService);
  private readonly publicApi = inject(PublicSpotsService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly key = crypto.randomUUID();

  protected readonly bookings = signal<SpotBooking[] | null>(null);
  protected readonly subscriptions = signal<SpotSubscription[]>([]);
  protected readonly error = signal<string | null>(null);
  /** La réservation dont l'annulation attend la confirmation, et le montant montré au client. */
  protected readonly cancelling = signal<string | null>(null);
  protected readonly quote = signal<SpotCancellationQuote | null>(null);
  protected readonly busy = signal(false);
  /** La règle d'annulation d'une place au mois, lue dans les réglages (F-CLI-41). */
  protected readonly terms = signal<SpotCancellationTerms | null>(null);

  private refresh: ReturnType<typeof setTimeout> | undefined;
  private refreshes = 0;

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.refresh));
    inject(Title).setTitle(this.translate.instant('mySpots.metaTitle'));
    this.load();
    this.publicApi.getSpotCancellationTerms().subscribe((terms) => this.terms.set(terms));
  }

  protected tone(status: string): 'verified' | 'pending' | 'danger' | 'neutral' {
    if (status === 'CONFIRMEE' || status === 'EN_COURS') {
      return 'verified';
    }
    if (status === 'EN_ATTENTE_PAIEMENT') {
      return 'pending';
    }
    return status.startsWith('ANNULEE') || status === 'EXPIREE' ? 'danger' : 'neutral';
  }

  protected payable(booking: SpotBooking): boolean {
    return booking.status === 'EN_ATTENTE_PAIEMENT' && booking.paymentMode !== 'ESPECES';
  }

  protected cancellable(booking: SpotBooking): boolean {
    return booking.status === 'EN_ATTENTE_PAIEMENT' || booking.status === 'CONFIRMEE';
  }

  protected pay(booking: SpotBooking): void {
    this.error.set(null);
    this.paymentApi
      .initiatePayment(`${this.key}-${booking.id}`, {
        reservationId: booking.id,
        channel: InitiatePaymentRequestChannelEnum.Wave,
        transactionType: InitiatePaymentRequestTransactionTypeEnum.Place,
      })
      .subscribe({
        next: (payment) => {
          sessionStorage.setItem('pm.payment.return', '/mes-places');
          const url = payment.checkoutUrl;
          if (url?.startsWith('/')) {
            void this.router.navigateByUrl(url);
          } else if (url) {
            window.location.assign(url);
          } else {
            this.load();
          }
        },
        error: (failure) => this.error.set(errorMessage(this.translate, problemCode(failure))),
      });
  }

  /** F-CLI-41 : le client voit ce qu'il récupère avant de confirmer. */
  protected askCancel(booking: SpotBooking): void {
    this.error.set(null);
    this.api.getSpotCancellationQuote(booking.id).subscribe({
      next: (quote) => {
        this.quote.set(quote);
        this.cancelling.set(booking.id);
      },
      error: (failure) => this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }

  protected keep(): void {
    this.cancelling.set(null);
    this.quote.set(null);
  }

  /** Le montant affiché est envoyé : s'il a changé, rien n'est annulé et le nouveau montant est montré. */
  protected confirmCancel(booking: SpotBooking): void {
    const shown = this.quote();
    if (!shown) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.api
      .cancelMySpotBooking(booking.id, { expectedRefundAmount: shown.refundAmount })
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.keep();
          this.load();
        },
        error: (failure) => {
          this.busy.set(false);
          if (problemCode(failure) === 'REFUND_CHANGED') {
            this.api.getSpotCancellationQuote(booking.id).subscribe((fresh) => {
              this.quote.set(fresh);
              this.error.set(
                this.translate.instant('mySpots.refundChanged', { amount: fresh.refundAmount }),
              );
            });
            return;
          }
          this.error.set(errorMessage(this.translate, problemCode(failure)));
          this.keep();
          this.load();
        },
      });
  }

  /** Une place au mois pas encore payée : la règle est montrée avant le paiement. */
  protected showTerms(booking: SpotBooking): boolean {
    return booking.unit === 'MOIS' && booking.status === 'EN_ATTENTE_PAIEMENT' && !!this.terms();
  }

  protected stop(subscription: SpotSubscription): void {
    this.act(this.api.stopMySpotSubscription(subscription.id));
  }

  private act(call: Observable<unknown>): void {
    this.error.set(null);
    call.subscribe({
      next: () => this.load(),
      error: (failure) => this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }

  /**
   * Au retour de l'agrégateur, la confirmation du paiement (webhook) peut arriver après l'affichage de la liste : tant
   * qu'une réservation en ligne attend son paiement, la liste est relue toutes les 5 secondes, une minute au plus.
   */
  private watch(list: SpotBooking[]): void {
    if (
      this.refresh !== undefined ||
      this.refreshes >= MAX_REFRESHES ||
      !list.some((b) => this.payable(b))
    ) {
      return;
    }
    this.refresh = setTimeout(() => {
      this.refresh = undefined;
      this.refreshes++;
      this.load();
    }, REFRESH_MS);
  }

  private load(): void {
    this.api.listMySpotBookings().subscribe((list) => {
      this.bookings.set(list);
      this.watch(list);
    });
    this.api.listMySpotSubscriptions().subscribe((list) => this.subscriptions.set(list));
  }
}
