import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { Features, Me, MeConversationsService, MeRolesEnum } from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { FeatureName, FeaturesService } from '../../core/features/features.service';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { LAUNCH_FEATURES } from '../../core/testing/features.fixture';
import { CLIENT } from '../../core/testing/session.fixture';
import { Footer } from './footer/footer';
import { Header } from './header/header';

describe('En-tête et pied de page (maquette Main, 9.7)', () => {
  const features = signal<Features>(LAUNCH_FEATURES);
  const user = signal<Me | null>(null);

  beforeEach(() => {
    features.set(LAUNCH_FEATURES);
    user.set(null);
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: MeConversationsService,
          useValue: { listMyConversations: () => of({ unread: 3, items: [] }) },
        },
        provideI18n(),
        {
          provide: AuthSession,
          useValue: {
            user,
            signedIn: () => !!user(),
            hasRole: (role: string) => !!user()?.roles.some((r) => r === role),
          },
        },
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
    expect(await texts(Header, 'nav a')).toEqual(['Louer', 'Acheter', 'Carte']);

    const footer = await texts(Footer, 'a');
    expect(footer).toEqual(['Louer un véhicule', 'Acheter un véhicule', 'Ouvrir mon espace']);
    expect(footer).not.toContain('Importer un véhicule');
    expect(footer).not.toContain('Répondre aux appels d’offres');
  });

  it('propose la déconnexion à un compte connecté (F-CLI-02)', async () => {
    user.set(CLIENT);

    expect(await texts(Header, '.header__actions .header__action')).toEqual([
      'Messages 3',
      'Awa',
      'Se déconnecter',
      'Publier mon véhicule',
    ]);
  });

  it('réserve le lien Administration aux administrateurs (9.7)', async () => {
    user.set(CLIENT);
    expect(await texts(Header, '.header__actions .header__action')).not.toContain('Administration');

    user.set({ ...CLIENT, roles: [MeRolesEnum.Admin] });
    expect(await texts(Header, '.header__actions .header__action')).toContain('Administration');
  });

  it('ne montre jamais un lien sans page, même si son module est activé', async () => {
    features.set({ ...LAUNCH_FEATURES, imports: true, tenders: true });

    expect(await texts(Header, 'nav a')).toEqual(['Louer', 'Acheter', 'Carte']);
    expect(await texts(Header, '.header__actions a')).toEqual([
      'Se connecter',
      'Publier mon véhicule',
    ]);
    expect(await texts(Footer, 'a')).toHaveLength(3);
  });
});
