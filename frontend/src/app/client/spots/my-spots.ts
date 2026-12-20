import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import {
  InitiatePaymentRequestChannelEnum,
  InitiatePaymentRequestTransactionTypeEnum,
  MePaymentsService,
  MeSpotBookingsService,
  SpotBooking,
  SpotSubscription,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { ReservationQr } from '../reservations/reservation-qr';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';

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
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly key = crypto.randomUUID();

  protected readonly bookings = signal<SpotBooking[] | null>(null);
  protected readonly subscriptions = signal<SpotSubscription[]>([]);
  protected readonly error = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('mySpots.metaTitle'));
    this.load();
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

  protected cancel(booking: SpotBooking): void {
    this.act(this.api.cancelMySpotBooking(booking.id));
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

  private load(): void {
    this.api.listMySpotBookings().subscribe((list) => this.bookings.set(list));
    this.api.listMySpotSubscriptions().subscribe((list) => this.subscriptions.set(list));
  }
}
