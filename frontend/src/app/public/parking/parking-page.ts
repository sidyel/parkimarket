import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { catchError, map, of, startWith, switchMap, tap } from 'rxjs';
import { PublicReviews, PublicReviewsService } from '../../api';
import {
  ListingCard as Card,
  PublicListingsService,
  PublicParking,
  PublicParkingsService,
} from '../../api';
import { injectPageStatus } from '../../core/http/page-status';
import { injectTransferred } from '../../core/http/transferred';
import { Seo, largest } from '../../core/seo/seo';
import { ReportButton } from '../../shared/report-button';
import { Badge } from '../../shared/ui/badge/badge';
import { Breadcrumb } from '../../shared/ui/breadcrumb/breadcrumb';
import { Button } from '../../shared/ui/button/button';
import { ListingCard } from '../../shared/ui/listing-card/listing-card';

type OfferType = 'LOCATION' | 'VENTE';

interface State {
  readonly parking: PublicParking | null;
  readonly missing: boolean;
}

interface Section {
  readonly type: OfferType;
  readonly items: readonly Card[];
  readonly total: number;
  readonly page: number;
}

/** F-CLI-15. La carte arrive au lot 4, la note avec les avis. */
@Component({
  selector: 'pm-parking-page',
  imports: [Badge, Breadcrumb, Button, ListingCard, ReportButton, RouterLink, TranslatePipe],
  templateUrl: './parking-page.html',
  styleUrl: './parking-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ParkingPage {
  private readonly api = inject(PublicParkingsService);
  private readonly listings = inject(PublicListingsService);
  private readonly reviewsApi = inject(PublicReviewsService);
  private readonly seo = inject(Seo);
  private readonly translate = inject(TranslateService);
  private readonly status = injectPageStatus();
  private readonly transferred = injectTransferred();

  protected readonly days = [1, 2, 3, 4, 5, 6, 7];
  protected readonly sections = signal<readonly Section[]>([]);
  protected readonly reviews = signal<PublicReviews | null>(null);

  private readonly state = toSignal(
    inject(ActivatedRoute).paramMap.pipe(
      map((params) => params.get('slug') ?? ''),
      switchMap((slug) => {
        this.sections.set([]);
        this.reviews.set(null);
        return this.transferred(`parking:${slug}`, this.api.getPublicParking(slug)).pipe(
          switchMap((parking) =>
            this.transferred(`reviews:${slug}`, this.reviewsApi.listPublicReviews(slug)).pipe(
              catchError(() => of(null)),
              map((reviews) => ({ parking, reviews })),
            ),
          ),
          tap(({ parking, reviews }) => {
            this.reviews.set(reviews);
            this.describe(parking, reviews);
            this.load(parking.slug, 'LOCATION', 1);
            this.load(parking.slug, 'VENTE', 1);
          }),
          map(({ parking }): State => ({ parking, missing: false })),
          catchError(() => {
            this.status.notFound();
            return of<State>({ parking: null, missing: true });
          }),
          startWith<State>({ parking: null, missing: false }),
        );
      }),
    ),
    { initialValue: { parking: null, missing: false } as State },
  );

  protected readonly crumbs = computed(() => {
    const parking = this.parking();
    return parking
      ? [
          { label: this.translate.instant('breadcrumb.home'), path: '/' },
          { label: parking.cityName, path: `/location-voiture/${parking.citySlug}` },
          { label: parking.name },
        ]
      : [];
  });

  protected readonly parking = computed(() => this.state().parking);
  protected readonly missing = computed(() => this.state().missing);

  /** SEO-01, SEO-03, 15.2 : l'établissement selon son type. */
  private describe(parking: PublicParking, reviews: PublicReviews | null): void {
    const kind = {
      PARKING: 'ParkingFacility',
      CONCESSION: 'AutoDealer',
      AGENCE_LOCATION: 'AutoRental',
      VENDEUR_INTERNATIONAL: 'AutoDealer',
    }[parking.type];
    this.seo.apply({
      template: 'parking',
      vars: { etablissement: parking.name, ville: parking.cityName },
      path: `/etablissement/${parking.slug}`,
      image: largest(parking.banner ?? parking.photos[0] ?? parking.logo),
      breadcrumbs: [
        { label: this.translate.instant('breadcrumb.home'), path: '/' },
        { label: parking.cityName, path: `/location-voiture/${parking.citySlug}` },
        { label: parking.name },
      ],
      jsonLd: [
        {
          '@type': kind,
          name: parking.name,
          description: parking.description,
          image: parking.photos.map((photo) => largest(photo)),
          address: {
            '@type': 'PostalAddress',
            streetAddress: parking.address,
            addressLocality: parking.cityName,
            addressCountry: 'SN',
          },
          // 15.2 : la note n'est publiée que s'il y a des avis visibles.
          ...(reviews && reviews.count > 0
            ? {
                aggregateRating: {
                  '@type': 'AggregateRating',
                  ratingValue: reviews.average,
                  reviewCount: reviews.count,
                },
              }
            : {}),
        },
      ],
    });
  }

  protected day(number: number) {
    return this.parking()?.openingHours.find((day) => day.day === number);
  }

  protected more(section: Section): void {
    this.load(this.parking()!.slug, section.type, section.page + 1);
  }

  private load(slug: string, type: OfferType, page: number): void {
    const none = undefined;
    const request = this.listings.searchListings(
      type,
      none,
      none,
      none,
      none,
      none,
      none,
      none,
      none,
      none,
      none,
      none,
      none,
      false,
      false,
      none,
      'RECENT',
      page,
      slug,
    );
    this.transferred(`parking:${slug}:${type}:${page}`, request).subscribe((result) => {
      this.sections.update((sections) => {
        const current = sections.find((section) => section.type === type);
        const next: Section = {
          type,
          items: [...(current?.items ?? []), ...result.items],
          total: result.total,
          page,
        };
        return [...sections.filter((section) => section.type !== type), next].sort((a, b) =>
          a.type.localeCompare(b.type),
        );
      });
    });
  }
}
