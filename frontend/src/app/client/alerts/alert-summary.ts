import { AlertCriteria } from '../../api';

/** Les morceaux lisibles d'une recherche enregistrée : ville, catégories, budget, etc. (F-CLI-17). */
export function summaryParts(criteria: AlertCriteria): { key: string; params?: object }[] {
  const parts: { key: string; params?: object }[] = [
    { key: `alerts.type.${criteria.type ?? 'LOCATION'}` },
  ];
  const pretty = (slug: string) => slug.replace(/-/g, ' ').replace(/^./, (c) => c.toUpperCase());
  if (criteria.city) {
    parts.push({ key: 'alerts.inCity', params: { city: pretty(criteria.city) } });
  }
  if (criteria.district) {
    parts.push({ key: 'alerts.inDistrict', params: { district: pretty(criteria.district) } });
  }
  for (const category of criteria.category ?? []) {
    parts.push({ key: 'alerts.category', params: { category: pretty(category) } });
  }
  if (criteria.priceMin || criteria.priceMax) {
    parts.push({
      key: 'alerts.budget',
      params: { min: criteria.priceMin ?? 0, max: criteria.priceMax ?? '…' },
    });
  }
  if (criteria.q) {
    parts.push({ key: 'alerts.keyword', params: { q: criteria.q } });
  }
  return parts;
}
