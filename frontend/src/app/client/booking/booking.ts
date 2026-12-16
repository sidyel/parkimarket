import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  CreateReservationRequest,
  CreateReservationRequestPaymentModeEnum,
  MeReservationsService,
  PublicListing,
  PublicListingsService,
  ReservationQuote,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Tracking } from '../../core/tracking/tracking';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Button } from '../../shared/ui/button/button';
import { AvailabilityCalendar } from './calendar/availability-calendar';
import { IdentityDocuments } from '../identity/identity-documents';

type Step = 'dates' | 'summary';

/**
 * F-CLI-20 à F-CLI-23, d'après docs/maquettes/Fiche.dc.html (choix du paiement et récapitulatif) et
 * Mobile.dc.html : la réservation tient en trois écrans — les dates et options, le récapitulatif avec
 * le mode de paiement, puis le suivi de la réservation. Obligatoire : les dates (RG-10, RG-11) ; l'âge
 * et le permis du conducteur seulement sans chauffeur (RG-14). Tout le reste est facultatif.
 */
@Component({
  selector: 'pm-booking',
  imports: [
    IdentityDocuments,
    AvailabilityCalendar,
    Button,
    FcfaPipe,
    FormsModule,
    RouterLink,
    TranslatePipe,
  ],
  templateUrl: './booking.html',
  styleUrl: './booking.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Booking {
  private readonly listings = inject(PublicListingsService);
  private readonly reservations = inject(MeReservationsService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly tracking = inject(Tracking);

  protected readonly listing = signal<PublicListing | null>(null);
  protected readonly missing = signal(false);
  protected readonly step = signal<Step>('dates');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly quote = signal<ReservationQuote | null>(null);

  protected readonly start = signal('');
  protected readonly end = signal('');
  protected readonly withChauffeur = signal(false);
  protected readonly chosen = signal<ReadonlySet<number>>(new Set());
  protected readonly birthDate = signal('');
  protected readonly licenseDate = signal('');
  protected readonly mode = signal<string | null>(null);

  protected readonly rental = computed(() => this.listing()?.rental ?? null);
  protected readonly offers = computed(() => this.quote()?.modes ?? []);
  protected readonly selected = computed(
    () => this.offers().find((offer) => offer.mode === this.mode()) ?? null,
  );
  protected readonly canQuote = computed(() => this.start() !== '' && this.end() !== '');

  constructor() {
    inject(Title).setTitle(this.translate.instant('booking.metaTitle'));
    const code = inject(ActivatedRoute).snapshot.paramMap.get('code') ?? '';
    this.listings.getPublicListingByCode(code).subscribe({
      next: (listing) => (listing.rental ? this.listing.set(listing) : this.missing.set(true)),
      error: () => this.missing.set(true),
    });
  }

  protected pickDates(range: { start: string; end: string }): void {
    this.error.set(null);
    this.start.set(range.start);
    this.end.set(range.end);
  }

  protected toggleOption(position: number, checked: boolean): void {
    const next = new Set(this.chosen());
    if (checked) {
      next.add(position);
    } else {
      next.delete(position);
    }
    this.chosen.set(next);
  }

  private request(): CreateReservationRequest {
    return {
      listingId: this.listing()!.id,
      start: this.start(),
      end: this.end(),
      withChauffeur: this.withChauffeur(),
      optionPositions: [...this.chosen()],
      ...this.tracking.attribution(),
      driverBirthDate: !this.withChauffeur() && this.birthDate() ? this.birthDate() : undefined,
      licenseDate: !this.withChauffeur() && this.licenseDate() ? this.licenseDate() : undefined,
    };
  }

  protected showSummary(): void {
    this.error.set(null);
    this.busy.set(true);
    this.reservations.quoteReservation(this.request()).subscribe({
      next: (quote) => {
        this.quote.set(quote);
        // MKT-02, MKT-11 : début de la réservation (`begin_checkout`, `InitiateCheckout`).
        this.tracking.event('begin_checkout', { currency: 'XOF', value: quote.totalAmount });
        // Le mode en ligne est proposé d'abord : c'est le plus protecteur pour le client.
        const first = quote.modes.find((offer) => offer.mode === 'EN_LIGNE') ?? quote.modes[0];
        this.mode.set(first ? first.mode : null);
        this.step.set('summary');
        this.busy.set(false);
      },
      error: (failure) => this.fail(failure),
    });
  }

  protected back(): void {
    this.error.set(null);
    this.step.set('dates');
  }

  protected reserve(): void {
    const mode = this.mode();
    if (!mode) {
      return;
    }
    this.error.set(null);
    this.busy.set(true);
    this.reservations
      .createReservation({
        ...this.request(),
        paymentMode: mode as CreateReservationRequestPaymentModeEnum,
      })
      .subscribe({
        next: (reservation) => void this.router.navigate(['/mes-reservations', reservation.id]),
        error: (failure) => this.fail(failure),
      });
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    const code = problemCode(failure);
    // Les codes propres à la réservation ont leur phrase dans `booking.errors` ; le reste, dans `errors`.
    const own = `booking.errors.${code}`;
    this.error.set(
      this.translate.instant(own) !== own
        ? this.translate.instant(own)
        : errorMessage(this.translate, code),
    );
  }
}
