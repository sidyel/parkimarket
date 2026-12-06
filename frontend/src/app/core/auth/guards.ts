import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthSession, Role } from './auth-session';

export const LOGIN_PATH = '/connexion';
export const CHANGE_PASSWORD_PATH = '/changer-mot-de-passe';

// Confort d'affichage seulement : chaque route de l'API contrôle elle-même l'accès (SEC-03).

/** Pages réservées aux comptes connectés ; impose le changement de mot de passe en attente. */
export const authGuard: CanActivateFn = async (_route, state) => {
  const session = inject(AuthSession);
  const router = inject(Router);
  await session.ready;
  const user = session.user();
  if (!user) {
    return router.createUrlTree([LOGIN_PATH], { queryParams: { retour: state.url } });
  }
  if (user.mustChangePassword && !state.url.startsWith(CHANGE_PASSWORD_PATH)) {
    return router.createUrlTree([CHANGE_PASSWORD_PATH]);
  }
  return true;
};

/** Pages réservées aux visiteurs. */
export const guestGuard: CanActivateFn = async () => {
  const session = inject(AuthSession);
  const router = inject(Router);
  await session.ready;
  return session.signedIn() ? router.createUrlTree(['/']) : true;
};

/** À placer après `authGuard`. */
export function roleGuard(role: Role): CanActivateFn {
  return async () => {
    const session = inject(AuthSession);
    const router = inject(Router);
    await session.ready;
    return session.hasRole(role) ? true : router.createUrlTree(['/']);
  };
}
