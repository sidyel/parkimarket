import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Features } from '../../api';
import { FeatureName, FeaturesService } from '../../core/features/features.service';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { LAUNCH_FEATURES } from '../../core/testing/features.fixture';
import { Footer } from './footer/footer';
import { Header } from './header/header';

describe('En-tête et pied de page (maquette Main, 9.7)', () => {
  const features = signal<Features>(LAUNCH_FEATURES);

  beforeEach(() => {
    features.set(LAUNCH_FEATURES);
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        {
          provide: FeaturesService,
          useValue: { isEnabled: (name: FeatureName) => features()[name] },
        },
      ],
    });
  });

  async function texts(component: typeof Header | typeof Footer, selector: string) {
    const fixture = TestBed.createComponent<Header | Footer>(component);
    await fixture.whenStable();
    return [...(fixture.nativeElement as HTMLElement).querySelectorAll(selector)].map((element) =>
      element.textContent!.trim(),
    );
  }

  it('masque les liens des modules désactivés au lancement', async () => {
    expect(await texts(Header, 'nav a')).toEqual(['Louer', 'Acheter', 'Places de parking']);

    const footer = await texts(Footer, 'a');
    expect(footer).toContain('Paiement sécurisé');
    expect(footer).not.toContain('Importer un véhicule');
    expect(footer).not.toContain('Répondre aux appels d’offres');
  });

  it('reproduit la maquette quand les modules sont activés', async () => {
    features.set({ ...LAUNCH_FEATURES, imports: true, tenders: true });

    expect(await texts(Header, 'nav a')).toEqual([
      'Louer',
      'Acheter',
      'À importer',
      'Places de parking',
      'Appels d’offres',
    ]);
    expect(await texts(Header, '.header__actions a')).toEqual([
      'Se connecter',
      'Publier mon véhicule',
    ]);
    expect(await texts(Footer, 'a')).toHaveLength(11);
  });
});
