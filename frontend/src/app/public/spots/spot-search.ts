import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Meta, Title } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  InitiatePaymentRequestChannelEnum,
  InitiatePaymentRequestTransactionTypeEnum,
  MePaymentsService,
  MeSpotBookingsService,
  PublicSpot,
  SpotCancellationTerms,
  PublicSpotsService,
  ReferentialItem,
  ReferentialsService,
  SpotBookingRequestPaymentModeEnum,
  SpotBookingRequestUnitEnum,
  SpotSubscriptionRequestPaymentModeEnum,
} from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Button } from '../../shared/ui/button/button';

/** F-CLI-40, F-CLI-41, F-CLI-42 : chercher une place libre, la réserver (ou s'abonner), en quelques champs. */
@Component({
  selector: 'pm-spot-search',
  imports: [Button, FcfaPipe, FormsModule, TranslatePipe],
  styleUrl: './spot-search.scss',
  templateUrl: './spot-search.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SpotSearch {
  private readonly spotsApi = inject(PublicSpotsService);
  private readonly bookingApi = inject(MeSpotBookingsService);
  private readonly paymentApi = inject(MePaymentsService);
  private readonly referentials = inject(ReferentialsService);
  private readonly session = inject(AuthSession);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly key = crypto.randomUUID();

  protected readonly cities = signal<ReferentialItem[]>([]);
  protected readonly results = signal<PublicSpot[] | null>(null);
  protected readonly chosen = signal<PublicSpot | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly types = ['COUVERTE', 'EXTERIEURE', 'GARDIENNEE'] as const;
  protected readonly modes = ['EN_LIGNE', 'ESPECES'] as const;

  protected city = '';
  protected type = '';
  protected from = '';
  protected to = '';

  protected unit = 'HEURE';
  /** F-CLI-41 : la règle d'annulation d'une place au mois, lue dans les réglages et montrée avant de payer. */
  protected readonly terms = signal<SpotCancellationTerms | null>(null);
  protected quantity = 1;
  protected start = '';
  protected plate = '';
  protected mode: 'EN_LIGNE' | 'ESPECES' = 'EN_LIGNE';

  constructor() {
    inject(Title).setTitle(this.translate.instant('spotSearch.metaTitle'));
    inject(Meta).updateTag({
      name: 'description',
      content: this.translate.instant('spotSearch.description'),
    });
    this.referentials.listReferential('cities').subscribe((list) => this.cities.set(list));
    this.spotsApi.getSpotCancellationTerms().subscribe((terms) => this.terms.set(terms));
    this.search();
  }

  protected search(): void {
    this.error.set(null);
    this.chosen.set(null);
    this.spotsApi
      .searchSpots(
        this.city || undefined,
        (this.type || undefined) as PublicSpot['type'] | undefined,
        undefined,
        this.from || undefined,
        this.to || undefined,
      )
      .subscribe({
        next: (list) => this.results.set(list),
        error: (failure) => this.error.set(errorMessage(this.translate, problemCode(failure))),
      });
  }

  protected choose(spot: PublicSpot): void {
    this.chosen.set(spot);
    this.start = this.from;
    this.unit = spot.pricePerHour ? 'HEURE' : spot.pricePerDay ? 'JOUR' : 'ABONNEMENT';
  }

  protected units(spot: PublicSpot): string[] {
    return [
      ...(spot.pricePerHour ? ['HEURE'] : []),
      ...(spot.pricePerDay ? ['JOUR'] : []),
      ...(spot.pricePerMonth ? ['MOIS', 'ABONNEMENT'] : []),
    ];
  }

  protected confirm(): void {
    const spot = this.chosen();
    if (!spot) {
      return;
    }
    if (!this.session.signedIn()) {
      void this.router.navigate(['/connexion'], { queryParams: { retour: this.router.url } });
      return;
    }
    this.error.set(null);
    this.busy.set(true);
    const failed = (failure: unknown) => {
      this.busy.set(false);
      this.error.set(errorMessage(this.translate, problemCode(failure)));
    };
    if (this.unit === 'ABONNEMENT') {
      this.bookingApi
        .createSpotSubscription({
          spotId: spot.id,
          start: this.start,
          plateNumber: this.plate,
          paymentMode: this.mode as SpotSubscriptionRequestPaymentModeEnum,
        })
        .subscribe({ next: () => this.done(), error: failed });
      return;
    }
    this.bookingApi
      .createSpotBooking({
        spotId: spot.id,
        unit: this.unit as SpotBookingRequestUnitEnum,
        quantity: this.quantity,
        start: this.start,
        plateNumber: this.plate,
        paymentMode: this.mode as SpotBookingRequestPaymentModeEnum,
      })
      .subscribe({
        next: (booking) => {
          if (booking.status === 'EN_ATTENTE_PAIEMENT' && booking.paymentMode !== 'ESPECES') {
            this.pay(booking.id, failed);
          } else {
            this.done();
          }
        },
        error: failed,
      });
  }

  /** Les abonnements démarrent par un premier mois à payer : on passe par « Mes places ». */
  private done(): void {
    this.busy.set(false);
    void this.router.navigateByUrl('/mes-places');
  }

  private pay(bookingId: string, failed: (failure: unknown) => void): void {
    this.paymentApi
      .initiatePayment(`${this.key}-${bookingId}`, {
        reservationId: bookingId,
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
            this.done();
          }
        },
        error: failed,
      });
  }
}
