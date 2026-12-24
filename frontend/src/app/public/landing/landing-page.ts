import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { catchError, combineLatest, forkJoin, map, of, startWith, switchMap, tap } from 'rxjs';
import { Landing, PublicLandingsService, PublicListingsService, SearchResult } from '../../api';
import { injectPageStatus } from '../../core/http/page-status';
import { injectTransferred } from '../../core/http/transferred';
import { Seo } from '../../core/seo/seo';
import { fcfa } from '../../shared/pipes/fcfa.pipe';
import { Breadcrumb } from '../../shared/ui/breadcrumb/breadcrumb';
import { ListingCard } from '../../shared/ui/listing-card/listing-card';

interface State {
  readonly landing: Landing | null;
  readonly result: SearchResult | null;
  readonly missing: boolean;
}

/**
 * SEO-20 : « Location 4x4 à Dakar », « Voitures à vendre à Thiès »… avec l'inventaire réel, un texte construit sur
 * les vraies données de la page et une FAQ. Indexée seulement à partir du seuil d'annonces fixé par l'administrateur.
 */
@Component({
  selector: 'pm-landing-page',
  imports: [Breadcrumb, ListingCard, RouterLink, TranslatePipe],
  templateUrl: './landing-page.html',
  styleUrl: './landing-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LandingPage {
  private readonly route = inject(ActivatedRoute);
  private readonly landings = inject(PublicLandingsService);
  private readonly listings = inject(PublicListingsService);
  private readonly seo = inject(Seo);
  private readonly translate = inject(TranslateService);
  private readonly status = injectPageStatus();
  private readonly transferred = injectTransferred();

  private readonly state = toSignal(
    combineLatest([this.route.data, this.route.paramMap]).pipe(
      switchMap(([data, params]) => {
        const type = data['type'] as 'location' | 'vente';
        const category = params.get('categorie') ?? '';
        const city = params.get('ville') ?? '';
        return this.transferred(
          `landing:${type}:${category}:${city}`,
          forkJoin({
            landing: this.landings.getLanding(type, category, city),
            result: this.listings.searchListings(
              type === 'vente' ? 'VENTE' : 'LOCATION',
              city,
              undefined,
              undefined,
              undefined,
              [category],
            ),
          }),
        ).pipe(
          tap(({ landing }) => this.describe(landing)),
          map(({ landing, result }): State => ({ landing, result, missing: false })),
          catchError(() => {
            this.status.notFound();
            this.seo.hide();
            return of<State>({ landing: null, result: null, missing: true });
          }),
          startWith<State>({ landing: null, result: null, missing: false }),
        );
      }),
    ),
    { initialValue: { landing: null, result: null, missing: false } as State },
  );

  protected readonly landing = computed(() => this.state().landing);
  protected readonly result = computed(() => this.state().result);
  protected readonly missing = computed(() => this.state().missing);
  protected readonly sale = computed(() => this.landing()?.type === 'VENTE');

  protected readonly heading = computed(() => {
    const landing = this.landing();
    return landing
      ? this.translate.instant(`landing.heading.${landing.type}`, {
          category: landing.categoryName,
          city: landing.cityName,
        })
      : '';
  });

  protected readonly price = computed(() => {
    const price = this.landing()?.minPrice;
    return price === undefined || price === null ? '' : fcfa(price);
  });

  /** La FAQ répond avec les vraies données de la page ; les questions viennent de `fr.json`. */
  protected readonly faq = computed(() => {
    const landing = this.landing();
    if (!landing) {
      return [];
    }
    const kind = landing.type === 'VENTE' ? 'sale' : 'rent';
    const params = {
      category: landing.categoryName,
      city: landing.cityName,
      price: this.price(),
      count: landing.listings,
    };
    return ['price', 'book', 'payment'].map((key) => ({
      question: this.translate.instant(`landing.faq.${kind}.${key}.q`, params),
      answer: this.translate.instant(`landing.faq.${kind}.${key}.a`, params),
    }));
  });

  protected readonly crumbs = computed(() => [
    { label: this.translate.instant('breadcrumb.home'), path: '/' },
    { label: this.heading() },
  ]);

  protected readonly searchLink = computed(() => {
    const landing = this.landing();
    return landing
      ? `/${landing.type === 'VENTE' ? 'voiture-a-vendre' : 'location-voiture'}/${landing.citySlug}`
      : '/';
  });

  private describe(landing: Landing): void {
    const kind = landing.type === 'VENTE' ? 'sale' : 'rent';
    const faq = ['price', 'book', 'payment'].map((key) => {
      const params = {
        category: landing.categoryName,
        city: landing.cityName,
        price: landing.minPrice === undefined ? '' : fcfa(landing.minPrice),
        count: landing.listings,
      };
      return {
        '@type': 'Question',
        name: this.translate.instant(`landing.faq.${kind}.${key}.q`, params),
        acceptedAnswer: {
          '@type': 'Answer',
          text: this.translate.instant(`landing.faq.${kind}.${key}.a`, params),
        },
      };
    });
    this.seo.apply({
      template: `city_category_${kind}`,
      vars: {
        categorie: landing.categoryName,
        lieu: `à ${landing.cityName}`,
        annonces: this.translate.instant(
          `landing.count.${landing.listings === 1 ? 'one' : 'many'}`,
          { count: landing.listings },
        ),
        prix: landing.minPrice === undefined ? '' : fcfa(landing.minPrice),
      },
      path: landing.path,
      // SEO-20 : sous le seuil d'annonces actives, la page existe mais n'est pas indexée.
      noindex: !landing.indexable,
      breadcrumbs: [
        { label: this.translate.instant('breadcrumb.home'), path: '/' },
        {
          label: this.translate.instant(`landing.heading.${landing.type}`, {
            category: landing.categoryName,
            city: landing.cityName,
          }),
        },
      ],
      jsonLd:
        landing.listings > 0
          ? [{ '@context': 'https://schema.org', '@type': 'FAQPage', mainEntity: faq }]
          : [],
    });
  }
}
