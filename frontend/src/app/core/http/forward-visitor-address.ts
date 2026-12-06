import { HttpInterceptorFn } from '@angular/common/http';
import { REQUEST_CONTEXT, inject } from '@angular/core';
import { VisitorContext } from '../../../visitor-address';

/**
 * Au rendu serveur, les appels à l'API partent du serveur Node : sans ceci, tous les visiteurs
 * auraient la même adresse et partageraient la limite de requêtes (SEC-04). Dans le navigateur,
 * il n'y a pas de contexte de rendu et rien n'est ajouté.
 */
export const forwardVisitorAddress: HttpInterceptorFn = (request, next) => {
  const context = inject(REQUEST_CONTEXT, { optional: true }) as VisitorContext | null;
  const address = context?.forwardedFor;
  return next(address ? request.clone({ setHeaders: { 'X-Forwarded-For': address } }) : request);
};
