import { DatePipe, isPlatformBrowser } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  PLATFORM_ID,
  computed,
  inject,
  signal,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { catchError, map, of, startWith, switchMap, tap } from 'rxjs';
import { PublicListing, PublicListingsService } from '../../api';
import { injectPageStatus } from '../../core/http/page-status';
import { injectTransferred } from '../../core/http/transferred';
import { Seo, largest } from '../../core/seo/seo';
import { Tracking } from '../../core/tracking/tracking';
import { FcfaPipe, fcfa } from '../../shared/pipes/fcfa.pipe';
import { FavoriteButton } from '../../shared/favorite-button';
import { ReportButton } from '../../shared/report-button';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';
import { Breadcrumb } from '../../shared/ui/breadcrumb/breadcrumb';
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
  imports: [
    Badge,
    Breadcrumb,
    Button,
    DatePipe,
    FavoriteButton,
    FcfaPipe,
    Gallery,
    ReportButton,
    RouterLink,
    TranslatePipe,
  ],
  templateUrl: './listing-page.html',
  styleUrl: './listing-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ListingPage {
  private readonly api = inject(PublicListingsService);
  private readonly seo = inject(Seo);
  private readonly tracking = inject(Tracking);
  private readonly translate = inject(TranslateService);
  private readonly status = injectPageStatus();
  private readonly transferred = injectTransferred();
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));

  private readonly state = toSignal(
    inject(ActivatedRoute).paramMap.pipe(
      map((params) => params.get('slug') ?? ''),
      switchMap((slug) => {
        const code = slug.slice(slug.lastIndexOf('-') + 1);
        return this.transferred(`listing:${code}`, this.api.getPublicListingByCode(code)).pipe(
          tap((listing) => {
            this.describe(listing);
            if (listing.path !== `/vehicule/${slug}`) {
              this.status.moved(listing.path);
            }
          }),
          map((listing): State => ({ listing, missing: false })),
          catchError((failure) => {
            if (failure?.status === 410) {
              this.status.gone();
            } else {
              this.status.notFound();
            }
            return of<State>({ listing: null, missing: true });
          }),
          startWith<State>({ listing: null, missing: false }),
        );
      }),
    ),
    { initialValue: { listing: null, missing: false } as State },
  );

  protected readonly crumbs = computed(() => {
    const listing = this.listing();
    return listing ? this.crumbsOf(listing) : [];
  });

  protected readonly listing = computed(() => this.state().listing);
  protected readonly missing = computed(() => this.state().missing);
  /** Code court de l'annonce, la fin de l'adresse : il sert au parcours de réservation (F-CLI-20). */
  protected readonly code = computed(() => {
    const path = this.listing()?.path ?? '';
    return path.slice(path.lastIndexOf('-') + 1);
  });
  protected readonly showPlan = signal(false);

  /** MKT-14 : partage de l'annonce par WhatsApp, avec son adresse publique. */
  protected shareOnWhatsapp(path: string, title: string): void {
    const text = `${title} ${window.location.origin}${path}`;
    window.open(`https://wa.me/?text=${encodeURIComponent(text)}`, '_blank', 'noopener');
  }

  /** SEO-01, SEO-03, 15.2 : titre, description, partage et fiche `Car` avec son offre. */
  private describe(listing: PublicListing): void {
    // F-PRO-65 : une vue est signalée par le navigateur seulement (le rendu serveur compterait les robots).
    if (this.browser) {
      this.api.recordListingView(listing.id).subscribe({ error: () => undefined });
    }
    const sale = listing.type === 'VENTE';
    const price = sale ? listing.sale?.price : listing.rental?.pricePerDay;
    const crumbs = this.crumbsOf(listing);
    // MKT-02, MKT-11 : fiche consultée (`view_item`, `ViewContent`).
    this.tracking.event('view_item', {
      currency: 'XOF',
      value: price,
      items: [{ item_id: listing.id, item_name: listing.title, price }],
    });
    this.seo.apply({
      template: sale ? 'listing_sale' : 'listing_rent',
      vars: {
        titre: listing.title,
        ville: listing.parking.cityName,
        etablissement: listing.parking.name,
        prix: price === undefined ? '' : fcfa(price),
      },
      path: listing.path,
      // SEO-04, MKT-13 : image de partage générée (photo, titre, prix, nom du site).
      image: `/api/v1/public/listings/${listing.id}/share-image`,
      breadcrumbs: crumbs,
      jsonLd: [
        {
          '@type': 'Car',
          name: listing.title,
          brand: { '@type': 'Brand', name: listing.vehicle.brandName },
          model: listing.vehicle.modelName,
          vehicleModelDate: listing.vehicle.year?.toString(),
          color: listing.vehicle.color,
          fuelType: listing.vehicle.fuel,
          numberOfSeats: listing.vehicle.seats,
          mileageFromOdometer: listing.vehicle.mileage
            ? { '@type': 'QuantitativeValue', value: listing.vehicle.mileage, unitCode: 'KMT' }
            : undefined,
          image: listing.photos.map((photo) => largest(photo)),
          offers:
            price === undefined
              ? undefined
              : {
                  '@type': 'Offer',
                  price,
                  priceCurrency: 'XOF',
                  availability:
                    listing.availability === 'AVAILABLE'
                      ? 'https://schema.org/InStock'
                      : 'https://schema.org/OutOfStock',
                  itemCondition:
                    listing.sale?.condition === 'NEUF'
                      ? 'https://schema.org/NewCondition'
                      : 'https://schema.org/UsedCondition',
                  areaServed: listing.parking.cityName,
                  seller: { '@type': 'Organization', name: listing.parking.name },
                },
        },
      ],
    });
  }

  private crumbsOf(listing: PublicListing) {
    const sale = listing.type === 'VENTE';
    const base = sale ? '/voiture-a-vendre' : '/location-voiture';
    return [
      { label: this.translate.instant('breadcrumb.home'), path: '/' },
      { label: this.translate.instant(sale ? 'breadcrumb.sale' : 'breadcrumb.rent'), path: base },
      { label: listing.parking.cityName, path: `${base}/${listing.parking.citySlug}` },
      { label: listing.title },
    ];
  }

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
