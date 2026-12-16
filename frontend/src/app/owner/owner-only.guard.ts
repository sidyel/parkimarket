import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { OwnerContext } from './owner-context';

/**
 * Finances, profil et équipe sont au propriétaire (matrice 2.1). Simple confort d'affichage : c'est l'API qui refuse
 * (SEC-03).
 */
export const ownerOnlyGuard: CanActivateFn = async () => {
  const context = inject(OwnerContext);
  const router = inject(Router);
  await context.ready();
  return context.current()?.owner === false ? router.createUrlTree(['/espace']) : true;
};
