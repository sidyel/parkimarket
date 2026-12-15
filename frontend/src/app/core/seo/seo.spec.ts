import { fill } from './seo';

describe('Modèles de titres et de descriptions (SEO-03)', () => {
  it('remplace les variables', () => {
    expect(
      fill('{titre} à louer à {ville} dès {prix} – {site}', {
        titre: 'Toyota Hiace 2020',
        ville: 'Dakar',
        prix: '40 000 FCFA',
        site: 'ParkiMarket',
      }),
    ).toBe('Toyota Hiace 2020 à louer à Dakar dès 40 000 FCFA – ParkiMarket');
  });

  it('fait disparaître une variable absente sans laisser de trou', () => {
    expect(fill('Location de voiture{lieu} – {site}', { site: 'ParkiMarket' })).toBe(
      'Location de voiture – ParkiMarket',
    );
    expect(fill('Voiture{lieu}. {nombre}', { lieu: ' à Thiès' })).toBe('Voiture à Thiès.');
  });
});
