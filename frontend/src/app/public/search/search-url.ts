import { ParamMap, Params } from '@angular/router';

export type OfferType = 'LOCATION' | 'VENTE';

/** Les filtres tels qu'ils apparaissent dans l'adresse (SEO-02, SEO-04). */
export interface Filters {
  brand?: string;
  model?: string;
  categories: string[];
  yearMin?: number;
  yearMax?: number;
  priceMin?: number;
  priceMax?: number;
  fuel?: string;
  gearbox?: string;
  seats?: number;
  chauffeur: boolean;
  airConditioning: boolean;
  keyword?: string;
  sort: 'RECENT' | 'PRICE_ASC' | 'PRICE_DESC';
  page: number;
}

const SORTS = {
  recents: 'RECENT',
  'prix-croissant': 'PRICE_ASC',
  'prix-decroissant': 'PRICE_DESC',
};

export type SortKey = keyof typeof SORTS;

export const SORT_KEYS = Object.keys(SORTS) as SortKey[];

function positive(value: string | null): number | undefined {
  const number = Number(value);
  return value && Number.isInteger(number) && number > 0 ? number : undefined;
}

function oneOf(value: string | null, allowed: readonly string[]): string | undefined {
  return value && allowed.includes(value) ? value : undefined;
}

/** Une adresse saisie à la main ne doit jamais provoquer d'erreur : l'inconnu est ignoré. */
export function readFilters(query: ParamMap): Filters {
  const sort = query.get('tri') as SortKey | null;
  return {
    brand: query.get('marque') ?? undefined,
    model: query.get('modele') ?? undefined,
    categories: query.getAll('categorie'),
    yearMin: positive(query.get('anneeMin')),
    yearMax: positive(query.get('anneeMax')),
    priceMin: positive(query.get('prixMin')),
    priceMax: positive(query.get('prixMax')),
    fuel: oneOf(query.get('carburant'), ['ESSENCE', 'DIESEL', 'HYBRIDE', 'ELECTRIQUE']),
    gearbox: oneOf(query.get('boite'), ['MANUELLE', 'AUTOMATIQUE']),
    seats: positive(query.get('places')),
    chauffeur: query.get('chauffeur') === 'oui',
    airConditioning: query.get('clim') === 'oui',
    keyword: query.get('q') ?? undefined,
    sort: sortOf(sort ?? 'recents'),
    page: positive(query.get('page')) ?? 1,
  };
}

export function sortOf(key: string): Filters['sort'] {
  return (SORTS[key as SortKey] ?? 'RECENT') as Filters['sort'];
}

export function toQuery(filters: Filters): Params {
  const sort = SORT_KEYS.find((key) => SORTS[key] === filters.sort);
  return {
    marque: filters.brand || undefined,
    modele: filters.model || undefined,
    categorie: filters.categories.length ? filters.categories : undefined,
    anneeMin: filters.yearMin,
    anneeMax: filters.yearMax,
    prixMin: filters.priceMin,
    prixMax: filters.priceMax,
    carburant: filters.fuel || undefined,
    boite: filters.gearbox || undefined,
    places: filters.seats,
    chauffeur: filters.chauffeur ? 'oui' : undefined,
    clim: filters.airConditioning ? 'oui' : undefined,
    q: filters.keyword || undefined,
    tri: sort === 'recents' ? undefined : sort,
    page: filters.page > 1 ? filters.page : undefined,
  };
}
