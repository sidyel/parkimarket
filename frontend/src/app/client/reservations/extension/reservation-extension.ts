import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  ExtensionQuote,
  InitiatePaymentRequestChannelEnum,
  MePaymentsService,
  MeReservationsService,
  ReservationExtension,
  ReservationExtensionStatusEnum,
} from '../../../api';
import { errorMessage } from '../../../core/errors/error-message';
import { problemCode } from '../../../core/errors/problem';
import { FcfaPipe } from '../../../shared/pipes/fcfa.pipe';
import { Button } from '../../../shared/ui/button/button';

/**
 * F-CLI-27 : prolonger une location en cours. Le prix s'affiche avant la demande ; l'établissement répond ; payé en
 * ligne, le supplément se règle dans le délai, sinon l'ancienne date de fin revient. Aucun champ obligatoire en dehors
 * de la nouvelle date de fin.
 */
@Component({
  selector: 'pm-reservation-extension',
  imports: [Button, DatePipe, FcfaPipe, FormsModule, TranslatePipe],
  templateUrl: './reservation-extension.html',
  styleUrl: './reservation-extension.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReservationExtensionPanel {
  private readonly reservations = inject(MeReservationsService);
  private readonly payments = inject(MePaymentsService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly key = crypto.randomUUID();

  readonly reservationId = input.required<string>();
  /** Statut de la réservation : la demande n'a de sens que pendant la location. */
  readonly status = input.required<string>();

  protected readonly extension = signal<ReservationExtension | null>(null);
  protected readonly end = signal('');
  protected readonly quote = signal<ExtensionQuote | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly channel = signal<InitiatePaymentRequestChannelEnum>(
    InitiatePaymentRequestChannelEnum.Wave,
  );
  protected readonly channels = Object.values(InitiatePaymentRequestChannelEnum).filter(
    (value) => value !== InitiatePaymentRequestChannelEnum.Especes,
  );

  protected readonly awaiting = computed(
    () => this.extension()?.status === ReservationExtensionStatusEnum.Demandee,
  );
  protected readonly toPay = computed(
    () => this.extension()?.status === ReservationExtensionStatusEnum.APayer,
  );
  /** Une nouvelle demande est possible pendant la location, sans demande en cours. */
  protected readonly canRequest = computed(
    () => this.status() === 'EN_COURS' && !this.awaiting() && !this.toPay(),
  );
  protected readonly visible = computed(() => this.status() === 'EN_COURS' || !!this.extension());

  constructor() {
    effect(() => this.load(this.reservationId()));
  }

  private load(id: string): void {
    this.reservations.getMyExtension(id).subscribe({
      next: (extension) => this.extension.set(extension),
      // 404 : aucune demande pour cette réservation.
      error: () => this.extension.set(null),
    });
  }

  protected changeEnd(value: string): void {
    this.end.set(value);
    this.quote.set(null);
  }

  protected price(): void {
    if (!this.end()) {
      return;
    }
    this.error.set(null);
    this.busy.set(true);
    this.reservations.quoteExtension(this.reservationId(), { end: this.end() }).subscribe({
      next: (quote) => {
        this.busy.set(false);
        this.quote.set(quote);
      },
      error: (failure: unknown) => this.fail(failure),
    });
  }

  protected request(): void {
    this.error.set(null);
    this.busy.set(true);
    this.reservations.extendReservation(this.reservationId(), { end: this.end() }).subscribe({
      next: (extension) => {
        this.busy.set(false);
        this.extension.set(extension);
        this.quote.set(null);
        this.end.set('');
      },
      error: (failure: unknown) => this.fail(failure),
    });
  }

  protected pay(): void {
    this.error.set(null);
    this.busy.set(true);
    this.payments
      .initiatePayment(this.key, { reservationId: this.reservationId(), channel: this.channel() })
      .subscribe({
        next: (payment) => {
          this.busy.set(false);
          const url = payment.checkoutUrl;
          if (!url) {
            this.load(this.reservationId());
          } else if (url.startsWith('/')) {
            void this.router.navigateByUrl(url);
          } else {
            window.location.assign(url);
          }
        },
        error: (failure: unknown) => this.fail(failure),
      });
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    this.error.set(errorMessage(this.translate, problemCode(failure)));
  }
}
