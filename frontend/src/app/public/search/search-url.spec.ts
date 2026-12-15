import { convertToParamMap } from '@angular/router';
import { readFilters, toQuery } from './search-url';

describe('Filtres de recherche dans l’adresse (F-CLI-11, SEO-02)', () => {
  it('relit ce qu’elle écrit', () => {
    const query = {
      categorie: ['suv', '4x4'],
      prixMin: '10000',
      boite: 'AUTOMATIQUE',
      chauffeur: 'oui',
      tri: 'prix-croissant',
      page: '2',
    };
    const filters = readFilters(convertToParamMap(query));

    expect(filters.categories).toEqual(['suv', '4x4']);
    expect(filters.sort).toBe('PRICE_ASC');
    expect(JSON.parse(JSON.stringify(toQuery(filters)))).toEqual({
      ...query,
      prixMin: 10000,
      page: 2,
    });
  });

  it('ignore les valeurs inconnues', () => {
    const filters = readFilters(
      convertToParamMap({ tri: 'note', boite: 'X', page: '-3', prixMin: 'abc' }),
    );

    expect(filters).toMatchObject({ sort: 'RECENT', page: 1 });
    expect(filters.gearbox).toBeUndefined();
    expect(filters.priceMin).toBeUndefined();
  });
});
