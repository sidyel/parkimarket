import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { catchError, map, of, startWith, switchMap, tap } from 'rxjs';
import { PublicListing, PublicListingsService } from '../../api';
import { injectPageStatus } from '../../core/http/page-status';
import { injectTransferred } from '../../core/http/transferred';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Badge } from '../../shared/ui/badge/badge';
import { Gallery } from './gallery';

interface State {
  readonly listing: PublicListing | null;
  readonly missing: boolean;
}

/**
 * F-CLI-14, d'après docs/maquettes/Fiche.dc.html et Mobile.dc.html. Réservation, paiement et
 * messagerie arrivent avec les lots 3 et 4 : aucune coordonnée ni bouton de contact ici.
 */
@Component({
  selector: 'pm-listing-page',
  imports: [Badge, FcfaPipe, Gallery, RouterLink, TranslatePipe],
  templateUrl: './listing-page.html',
  styleUrl: './listing-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ListingPage {
  private readonly api = inject(PublicListingsService);
  private readonly title = inject(Title);
  private readonly status = injectPageStatus();
  private readonly transferred = injectTransferred();

  private readonly state = toSignal(
    inject(ActivatedRoute).paramMap.pipe(
      map((params) => params.get('slug') ?? ''),
      switchMap((slug) => {
        const code = slug.slice(slug.lastIndexOf('-') + 1);
        return this.transferred(`listing:${code}`, this.api.getPublicListingByCode(code)).pipe(
          tap((listing) => {
            this.title.setTitle(`${listing.title} – ParkiMarket`);
            if (listing.path !== `/vehicule/${slug}`) {
              this.status.moved(listing.path);
            }
          }),
          map((listing): State => ({ listing, missing: false })),
          catchError(() => {
            this.status.notFound();
            return of<State>({ listing: null, missing: true });
          }),
          startWith<State>({ listing: null, missing: false }),
        );
      }),
    ),
    { initialValue: { listing: null, missing: false } as State },
  );

  protected readonly listing = computed(() => this.state().listing);
  protected readonly missing = computed(() => this.state().missing);
  protected readonly showPlan = signal(false);

  /** Les quatre repères de la maquette, sans les informations que la fiche n'a pas. */
  protected readonly facts = computed(() => {
    const listing = this.listing();
    if (!listing) {
      return [];
    }
    const car = listing.vehicle;
    return [
      { label: 'listing.seats', value: car.seats ? String(car.seats) : null, key: null },
      {
        label: 'search.gearbox',
        value: null,
        key: car.gearbox && `vehicles.gearbox.${car.gearbox}`,
      },
      { label: 'search.fuel', value: null, key: car.fuel && `vehicles.fuel.${car.fuel}` },
      {
        label: 'listing.kmIncluded',
        value: listing.conditions?.kmIncludedPerDay
          ? `${listing.conditions.kmIncludedPerDay} km`
          : null,
        key: null,
      },
    ].filter((fact) => fact.value || fact.key);
  });

  protected readonly details = computed(() => {
    const car = this.listing()?.vehicle;
    if (!car) {
      return [];
    }
    const rows: { label: string; value: string | number | undefined }[] = [
      { label: 'search.brand', value: car.brandName },
      { label: 'search.model', value: car.modelName },
      { label: 'listing.trim', value: car.trimLevel },
      { label: 'search.year', value: car.year },
      { label: 'search.category', value: car.categoryName },
      { label: 'listing.color', value: car.color },
      { label: 'listing.doors', value: car.doors },
      {
        label: 'listing.mileage',
        value: car.mileage === undefined ? undefined : `${car.mileage} km`,
      },
    ];
    return rows.filter((row) => row.value !== undefined && row.value !== '');
  });

  protected readonly deposit = computed(
    () => this.listing()?.rental?.deposit ?? this.listing()?.conditions?.deposit,
  );
}
