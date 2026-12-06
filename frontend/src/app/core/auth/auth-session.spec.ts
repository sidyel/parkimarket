import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree } from '@angular/router';
import { provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { MeRolesEnum, provideApi } from '../../api';
import { sessionOf } from '../testing/session.fixture';
import { AuthSession, SESSION_FLAG } from './auth-session';
import { authInterceptor } from './auth.interceptor';
import { authGuard, guestGuard, roleGuard } from './guards';

describe('Connexion côté navigateur (F-CLI-02, SEC-02)', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideApi(''),
      ],
    });
  });

  const http = () => TestBed.inject(HttpTestingController);

  function signIn(user: Parameters<typeof sessionOf>[0] = {}) {
    const session = TestBed.inject(AuthSession);
    session.login('+221771234567', 'Dakar2026').subscribe();
    http().expectOne('/api/v1/auth/login').flush(sessionOf(user));
    return session;
  }

  function guard(run: typeof authGuard, url = '/changer-mot-de-passe') {
    return TestBed.runInInjectionContext(
      () =>
        run({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot) as Promise<
          boolean | UrlTree
        >,
    );
  }

  const address = (result: boolean | UrlTree) =>
    result instanceof UrlTree ? TestBed.inject(Router).serializeUrl(result) : result;

  it('garde le jeton en mémoire, jamais dans le stockage du navigateur', () => {
    const session = signIn();

    expect(session.accessToken()).toBe('jeton');
    expect(JSON.stringify({ ...localStorage })).not.toContain('jeton');
    expect(localStorage.getItem(SESSION_FLAG)).toBe('1');
  });

  it('retrouve la connexion au démarrage grâce au cookie', async () => {
    localStorage.setItem(SESSION_FLAG, '1');

    const session = TestBed.inject(AuthSession);
    http().expectOne('/api/v1/auth/refresh').flush(sessionOf());

    expect(await session.ready).toBe(true);
    expect(session.user()?.firstName).toBe('Awa');
  });

  it('n’appelle rien pour un visiteur', async () => {
    expect(await TestBed.inject(AuthSession).ready).toBe(false);
    http().expectNone('/api/v1/auth/refresh');
  });

  it('ajoute le jeton aux seules routes protégées', () => {
    signIn();
    const client = TestBed.inject(HttpClient);

    client.get('/api/v1/me').subscribe();
    client.get('/api/v1/public/features').subscribe();

    expect(http().expectOne('/api/v1/me').request.headers.get('Authorization')).toBe(
      'Bearer jeton',
    );
    expect(http().expectOne('/api/v1/public/features').request.headers.has('Authorization')).toBe(
      false,
    );
  });

  it('renouvelle un jeton expiré une seule fois pour plusieurs requêtes', async () => {
    signIn();
    const client = TestBed.inject(HttpClient);
    const first = firstValueFrom(client.get('/api/v1/me'));
    const second = firstValueFrom(client.get('/api/v1/me/favorites'));
    const expired = { status: 401, statusText: 'Unauthorized' };

    http().expectOne('/api/v1/me').flush(null, expired);
    http().expectOne('/api/v1/me/favorites').flush(null, expired);
    http().expectOne('/api/v1/auth/refresh').flush(sessionOf({}, 'neuf'));
    // Le renouvellement passe par une promesse (verrou entre onglets).
    await new Promise((resolve) => setTimeout(resolve));

    const retried = http().expectOne('/api/v1/me');
    expect(retried.request.headers.get('Authorization')).toBe('Bearer neuf');
    retried.flush({});
    http().expectOne('/api/v1/me/favorites').flush({});
    await Promise.all([first, second]);
  });

  it('ferme la connexion quand le renouvellement est refusé', async () => {
    const session = signIn();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const request = firstValueFrom(TestBed.inject(HttpClient).get('/api/v1/me'));
    const refused = { status: 401, statusText: 'Unauthorized' };

    http().expectOne('/api/v1/me').flush(null, refused);
    http().expectOne('/api/v1/auth/refresh').flush({ code: 'SESSION_EXPIRED' }, refused);

    await expect(request).rejects.toBeTruthy();
    expect(session.signedIn()).toBe(false);
    expect(localStorage.getItem(SESSION_FLAG)).toBeNull();
    expect(navigate).toHaveBeenCalledWith('/connexion');
  });

  it('oublie le compte à la déconnexion, même sans réseau', () => {
    const session = signIn();

    session.logout().subscribe();
    http().expectOne('/api/v1/auth/logout').error(new ProgressEvent('error'));

    expect(session.signedIn()).toBe(false);
  });

  it('renvoie un visiteur vers la connexion en retenant la page demandée (SEC-03)', async () => {
    expect(address(await guard(authGuard))).toBe('/connexion?retour=%2Fchanger-mot-de-passe');
    expect(await guard(guestGuard)).toBe(true);
  });

  it('impose le changement de mot de passe en attente', async () => {
    signIn({ mustChangePassword: true });

    expect(address(await guard(authGuard, '/mon-compte'))).toBe('/changer-mot-de-passe');
    expect(await guard(authGuard)).toBe(true);
    expect(address(await guard(guestGuard))).toBe('/');
  });

  it('réserve une page à un rôle, le super-administrateur étant administrateur', async () => {
    const session = signIn();
    expect(address(await guard(roleGuard('ADMIN')))).toBe('/');

    session.login('x', 'y').subscribe();
    http()
      .expectOne('/api/v1/auth/login')
      .flush(sessionOf({ roles: [MeRolesEnum.SuperAdmin] }));
    expect(await guard(roleGuard('ADMIN'))).toBe(true);
  });
});
