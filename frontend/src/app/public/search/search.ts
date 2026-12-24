import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { catchError, combineLatest, map, of, shareReplay, startWith, switchMap } from 'rxjs';
import {
  AlertCriteria,
  Landing,
  PublicLandingsService,
  PublicListingsService,
  ReferentialItem,
  ReferentialsService,
  SearchResult,
} from '../../api';
import { injectPageStatus } from '../../core/http/page-status';
import { injectTransferred } from '../../core/http/transferred';
import { Seo } from '../../core/seo/seo';
import { fcfa } from '../../shared/pipes/fcfa.pipe';
import { Tracking } from '../../core/tracking/tracking';
import { Breadcrumb } from '../../shared/ui/breadcrumb/breadcrumb';
import { Button } from '../../shared/ui/button/button';
import { CreateAlert } from './create-alert';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';
import { ListingCard } from '../../shared/ui/listing-card/listing-card';
import { Filters, OfferType, SORT_KEYS, readFilters, sortOf, toQuery } from './search-url';

interface Place {
  readonly type: OfferType;
  /** Premier segment de l'adresse : location-voiture, location-4x4, voiture-a-vendre. */
  readonly base: string;
  readonly category?: string;
  readonly city: string | null;
  readonly district: string | null;
  readonly filters: Filters;
}

interface State {
  readonly result: SearchResult | null;
  readonly failed: boolean;
}

const text = () => new FormControl('', { nonNullable: true });
const flag = () => new FormControl(false, { nonNullable: true });

/** F-CLI-11, F-CLI-12, d'après docs/maquettes/Recherche.dc.html. */
@Component({
  selector: 'pm-search',
  imports: [
    Breadcrumb,
    Button,
    CreateAlert,
    Field,
    FieldControl,
    ListingCard,
    ReactiveFormsModule,
    RouterLink,
    TranslatePipe,
  ],
  templateUrl: './search.html',
  styleUrl: './search.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Search {
  private readonly api = inject(PublicListingsService);
  private readonly referentials = inject(ReferentialsService);
  private readonly landings = inject(PublicLandingsService);
  private readonly status = injectPageStatus();
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly seo = inject(Seo);
  private readonly tracking = inject(Tracking);
  private readonly transferred = injectTransferred();

  private readonly cities$ = this.referentials.listReferential('cities').pipe(shareReplay(1));
  protected readonly cities = toSignal(this.cities$, { initialValue: [] });
  protected readonly categories = this.list('categories');
  protected readonly brands = this.list('brands');
  protected readonly districts = signal<readonly ReferentialItem[]>([]);
  protected readonly models = signal<readonly ReferentialItem[]>([]);
  protected readonly sortKeys = SORT_KEYS;
  protected readonly skeletons = [1, 2, 3, 4];
  protected readonly filtersOpen = signal(false);

  private readonly place$ = combineLatest([
    this.route.data,
    this.route.paramMap,
    this.route.queryParamMap,
    this.route.url,
  ]).pipe(
    map(([data, params, query, url]): Place => {
      const filters = readFilters(query);
      // SEO-02 : `location-4x4/saint-louis` porte la catégorie dans son premier segment.
      const first = url[0]?.path ?? '';
      const fromAddress = /^location-(.+)$/.exec(first)?.[1];
      const category =
        (data['category'] as string | undefined) ??
        (fromAddress && fromAddress !== 'voiture' ? fromAddress : undefined);
      if (category && !filters.categories.length) {
        filters.categories = [category];
      }
      return {
        type: data['type'] as OfferType,
        base: first || (data['base'] as string),
        category,
        city: params.get('ville'),
        district: params.get('quartier'),
        filters,
      };
    }),
  );

  protected readonly place = toSignal(this.place$, { requireSync: true });

  private readonly state = toSignal(
    toObservable(this.place).pipe(
      switchMap((place) =>
        this.transferred(
          `search:${JSON.stringify([place.type, place.city, place.district, place.filters])}`,
          this.request(place),
        ).pipe(
          map((result): State => ({ result, failed: false })),
          startWith<State>({ result: null, failed: false }),
          catchError(() => of<State>({ result: null, failed: true })),
        ),
      ),
    ),
    { initialValue: { result: null, failed: false } as State },
  );

  /**
   * SEO-02, SEO-20 : une page ville (ou ville × catégorie) sans filtre porte un texte construit sur ses vraies
   * données, une FAQ et son propre seuil d'indexation. `missing` : la catégorie n'existe pas.
   */
  private readonly landingState = toSignal(
    toObservable(this.place).pipe(
      switchMap((place) => {
        if (!place.city || place.district) {
          return of<{ landing: Landing | null; missing: boolean }>({
            landing: null,
            missing: false,
          });
        }
        const type = place.type === 'VENTE' ? 'vente' : 'location';
        return this.transferred(
          `landing:${type}:${place.city}:${place.category ?? ''}`,
          this.landings.getLanding(type, place.city, place.category),
        ).pipe(
          map((landing) => ({ landing, missing: false })),
          catchError((error: { status?: number }) =>
            of({ landing: null, missing: error.status === 404 && !!place.category }),
          ),
        );
      }),
    ),
    { initialValue: { landing: null as Landing | null, missing: false } },
  );

  protected readonly landing = computed(() => this.landingState().landing);

  protected readonly faq = computed(() => {
    const landing = this.landing();
    if (!landing || landing.listings === 0) {
      return [];
    }
    const kind = landing.type === 'VENTE' ? 'sale' : 'rent';
    const params = {
      category: landing.categoryName ?? this.translate.instant('landing.anyCategory'),
      city: landing.cityName,
      price: landing.minPrice === undefined ? '' : fcfa(landing.minPrice),
      count: landing.listings,
    };
    return ['price', 'book', 'payment'].map((key) => ({
      question: this.translate.instant(`landing.faq.${kind}.${key}.q`, params),
      answer: this.translate.instant(`landing.faq.${kind}.${key}.a`, params),
    }));
  });

  protected readonly result = computed(() => this.state().result);

  /** F-CLI-17 : la recherche en cours, telle qu'elle serait enregistrée comme alerte. */
  protected readonly alertCriteria = computed<AlertCriteria>(() => {
    const place = this.place();
    const f = place.filters;
    return {
      type: place.type as AlertCriteria['type'],
      city: place.city ?? undefined,
      district: place.district ?? undefined,
      brand: f.brand,
      model: f.model,
      category: f.categories.length ? f.categories : undefined,
      yearMin: f.yearMin,
      yearMax: f.yearMax,
      priceMin: f.priceMin,
      priceMax: f.priceMax,
      fuel: f.fuel,
      gearbox: f.gearbox,
      seats: f.seats,
      chauffeur: f.chauffeur || undefined,
      airConditioning: f.airConditioning || undefined,
      q: f.keyword,
    };
  });
  protected readonly failed = computed(() => this.state().failed);

  protected readonly cityName = computed(
    () => this.cities().find((city) => city.slug === this.place().city)?.name ?? null,
  );
  protected readonly districtName = computed(
    () => this.districts().find((item) => item.slug === this.place().district)?.name ?? null,
  );

  /** SEO-04 : un filtre ou un tri sort la page de l'index. */
  protected readonly filteredPage = computed(() => {
    const place = this.place();
    return (
      place.filters.sort !== 'RECENT' ||
      !!(
        place.filters.brand ||
        place.filters.model ||
        place.filters.fuel ||
        place.filters.gearbox
      ) ||
      [
        place.filters.yearMin,
        place.filters.yearMax,
        place.filters.priceMin,
        place.filters.priceMax,
        place.filters.seats,
        place.filters.keyword,
      ].some((value) => !!value) ||
      place.filters.chauffeur ||
      place.filters.airConditioning ||
      place.filters.categories.length > (place.category ? 1 : 0)
    );
  });

  protected readonly heading = computed(() => {
    const place = this.place();
    const where = this.districtName() ?? this.cityName();
    const category = this.categories().find((item) => item.slug === place.category)?.name;
    const heading: string = category
      ? this.translate.instant('search.headingCategory', { category })
      : this.translate.instant(`search.heading.${place.type}`);
    return where ? this.translate.instant('search.headingAt', { heading, where }) : heading;
  });

  protected readonly crumbs = computed(() => [
    { label: this.translate.instant('breadcrumb.home'), path: '/' },
    { label: this.heading() },
  ]);

  protected readonly pages = computed(() => {
    const result = this.result();
    return result ? Math.max(1, Math.ceil(result.total / result.pageSize)) : 1;
  });

  protected readonly form = new FormGroup({
    city: text(),
    district: text(),
    brand: text(),
    model: text(),
    priceMin: text(),
    priceMax: text(),
    yearMin: text(),
    yearMax: text(),
    fuel: text(),
    gearbox: text(),
    seats: text(),
    keyword: text(),
    chauffeur: flag(),
    airConditioning: flag(),
  });

  protected readonly selected = computed(() => new Set(this.place().filters.categories));

  constructor() {
    effect(() => {
      const place = this.place();
      const found = this.result();
      if (!found) {
        return;
      }
      const where = this.districtName() ?? this.cityName();
      const filtered = this.filteredPage();
      const path = `/${place.base}${place.city ? `/${place.city}` : ''}${place.district ? `/${place.district}` : ''}`;
      // MKT-02, MKT-11 : recherche affichée (`search`, `Search`).
      this.tracking.event('search', { search_term: place.filters.keyword ?? '' });
      const { landing, missing } = this.landingState();
      if (missing) {
        this.status.notFound();
        this.seo.hide();
        return;
      }
      const count = this.translate.instant(`search.count.${found.total === 1 ? 'one' : 'many'}`, {
        count: found.total,
      });
      const faq = this.faq();
      const kind = place.type === 'VENTE' ? 'sale' : 'rent';
      // SEO-20 : sans filtre, la page ville utilise les modèles « ville × catégorie » et son seuil d'indexation.
      const useLanding = !!landing && !filtered;
      this.seo.apply({
        template: useLanding
          ? `city_category_${kind}`
          : place.type === 'VENTE'
            ? 'search_sale'
            : 'search_rent',
        vars: useLanding
          ? {
              categorie: landing.categoryName ?? this.translate.instant('landing.anyCategory'),
              lieu: `à ${landing.cityName}`,
              annonces: this.translate.instant(
                `landing.count.${landing.listings === 1 ? 'one' : 'many'}`,
                { count: landing.listings },
              ),
              prix: landing.minPrice === undefined ? '' : fcfa(landing.minPrice),
            }
          : { lieu: where ? ` à ${where}` : '', nombre: count },
        path: place.filters.page > 1 && !filtered ? `${path}?page=${place.filters.page}` : path,
        // SEO-04 : les filtres et les tris ne s'indexent pas ; la pagination, oui.
        noindex: filtered || (useLanding ? !landing.indexable : found.total === 0),
        breadcrumbs: this.crumbs(),
        jsonLd:
          useLanding && faq.length
            ? [
                {
                  '@context': 'https://schema.org',
                  '@type': 'FAQPage',
                  mainEntity: faq.map((entry) => ({
                    '@type': 'Question',
                    name: entry.question,
                    acceptedAnswer: { '@type': 'Answer', text: entry.answer },
                  })),
                },
              ]
            : [],
      });
    });
    this.place$.pipe(takeUntilDestroyed()).subscribe((place) => this.fill(place));
  }

  protected apply(): void {
    const value = this.form.getRawValue();
    const number = (entry: unknown) => (Number(entry) > 0 ? Math.trunc(Number(entry)) : undefined);
    this.filtersOpen.set(false);
    this.go(
      {
        ...this.place().filters,
        brand: value.brand,
        model: value.model,
        priceMin: number(value.priceMin),
        priceMax: number(value.priceMax),
        yearMin: number(value.yearMin),
        yearMax: number(value.yearMax),
        fuel: value.fuel,
        gearbox: value.gearbox,
        seats: number(value.seats),
        keyword: value.keyword.trim(),
        chauffeur: value.chauffeur,
        airConditioning: value.airConditioning,
        page: 1,
      },
      value.city || null,
      value.city === this.place().city ? value.district || null : null,
    );
  }

  protected toggle(change: Partial<Filters>): void {
    this.go({ ...this.place().filters, ...change, page: 1 });
  }

  protected toggleCategory(slug: string): void {
    const categories = new Set(this.selected());
    if (!categories.delete(slug)) {
      categories.add(slug);
    }
    this.toggle({ categories: [...categories] });
  }

  protected sortBy(key: string): void {
    this.toggle({ sort: sortOf(key) });
  }

  protected clear(): void {
    void this.router.navigate(this.path(this.place().city, null));
  }

  protected pageQuery(page: number) {
    return toQuery({ ...this.place().filters, page });
  }

  protected path(city: string | null, district: string | null): string[] {
    // L'adresse d'une catégorie ne vaut que pour elle : sinon on revient à la location.
    const place = this.place();
    const base =
      place.category && !this.selected().has(place.category) ? 'location-voiture' : place.base;
    return ['/', base, ...(city ? [city] : []), ...(city && district ? [district] : [])];
  }

  protected switchType(type: OfferType): void {
    const base = type === 'VENTE' ? 'voiture-a-vendre' : 'location-voiture';
    const city = this.place().city;
    void this.router.navigate(['/', base, ...(city ? [city] : [])]);
  }

  private go(filters: Filters, city = this.place().city, district = this.place().district): void {
    const category = this.place().category;
    const kept = category && filters.categories.length === 1 && filters.categories[0] === category;
    const base = category && !kept ? 'location-voiture' : this.place().base;
    void this.router.navigate(
      ['/', base, ...(city ? [city] : []), ...(city && district ? [district] : [])],
      {
        queryParams: toQuery(kept ? { ...filters, categories: [] } : filters),
      },
    );
  }

  private list(type: string) {
    return toSignal(this.referentials.listReferential(type), { initialValue: [] });
  }

  private fill(place: Place): void {
    const filters = place.filters;
    const string = (value: number | undefined) => (value === undefined ? '' : String(value));
    this.form.setValue({
      city: place.city ?? '',
      district: place.district ?? '',
      brand: filters.brand ?? '',
      model: filters.model ?? '',
      priceMin: string(filters.priceMin),
      priceMax: string(filters.priceMax),
      yearMin: string(filters.yearMin),
      yearMax: string(filters.yearMax),
      fuel: filters.fuel ?? '',
      gearbox: filters.gearbox ?? '',
      seats: string(filters.seats),
      keyword: filters.keyword ?? '',
      chauffeur: filters.chauffeur,
      airConditioning: filters.airConditioning,
    });
    this.loadModels(filters.brand ?? '');
    this.loadDistricts(place.city);
  }

  protected loadModels(brandId: string): void {
    if (!brandId) {
      this.models.set([]);
      return;
    }
    this.referentials
      .listReferential('models', brandId)
      .subscribe((models) => this.models.set(models));
  }

  private loadDistricts(slug: string | null): void {
    const load = (cities: readonly ReferentialItem[]) => {
      const city = cities.find((item) => item.slug === slug);
      if (!city) {
        this.districts.set([]);
        return;
      }
      this.referentials
        .listReferential('districts', city.id)
        .subscribe((districts) => this.districts.set(districts));
    };
    this.cities$.subscribe(load);
  }

  private request(place: Place) {
    const f = place.filters;
    return this.api.searchListings(
      place.type,
      place.city ?? undefined,
      place.district ?? undefined,
      f.brand,
      f.model,
      f.categories.length ? f.categories : undefined,
      f.yearMin,
      f.yearMax,
      f.priceMin,
      f.priceMax,
      f.fuel as never,
      f.gearbox as never,
      f.seats,
      f.chauffeur,
      f.airConditioning,
      f.keyword,
      f.sort,
      f.page,
    );
  }
}
