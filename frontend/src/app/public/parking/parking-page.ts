import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { catchError, map, of, startWith, switchMap, tap } from 'rxjs';
import {
  ListingCard as Card,
  PublicListingsService,
  PublicParking,
  PublicParkingsService,
} from '../../api';
import { injectPageStatus } from '../../core/http/page-status';
import { injectTransferred } from '../../core/http/transferred';
import { Badge } from '../../shared/ui/badge/badge';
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
  imports: [Badge, Button, ListingCard, RouterLink, TranslatePipe],
  templateUrl: './parking-page.html',
  styleUrl: './parking-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ParkingPage {
  private readonly api = inject(PublicParkingsService);
  private readonly listings = inject(PublicListingsService);
  private readonly title = inject(Title);
  private readonly status = injectPageStatus();
  private readonly transferred = injectTransferred();

  protected readonly days = [1, 2, 3, 4, 5, 6, 7];
  protected readonly sections = signal<readonly Section[]>([]);

  private readonly state = toSignal(
    inject(ActivatedRoute).paramMap.pipe(
      map((params) => params.get('slug') ?? ''),
      switchMap((slug) => {
        this.sections.set([]);
        return this.transferred(`parking:${slug}`, this.api.getPublicParking(slug)).pipe(
          tap((parking) => {
            this.title.setTitle(`${parking.name} – ParkiMarket`);
            this.load(parking.slug, 'LOCATION', 1);
            this.load(parking.slug, 'VENTE', 1);
          }),
          map((parking): State => ({ parking, missing: false })),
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

  protected readonly parking = computed(() => this.state().parking);
  protected readonly missing = computed(() => this.state().missing);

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
