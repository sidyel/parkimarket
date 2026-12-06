import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { problemCode } from '../errors/problem';
import { AuthSession } from './auth-session';

/** Les routes publiques et d'authentification se passent de jeton d'accès. */
function needsToken(url: string): boolean {
  return (
    url.includes('/api/v1/') && !url.includes('/api/v1/public/') && !url.includes('/api/v1/auth/')
  );
}

/** Ajoute le jeton d'accès et le renouvelle une fois quand il a expiré (SEC-02). */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!needsToken(request.url)) {
    return next(request);
  }
  const session = inject(AuthSession);
  const router = inject(Router);
  const send = () => {
    const token = session.accessToken();
    return next(
      token ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request,
    );
  };
  const hadToken = session.accessToken() !== null;

  return send().pipe(
    catchError((error: unknown) => {
      if (problemCode(error) === 'PASSWORD_CHANGE_REQUIRED') {
        void router.navigateByUrl('/changer-mot-de-passe');
      }
      if (!hadToken || !(error instanceof HttpErrorResponse) || error.status !== 401) {
        return throwError(() => error);
      }
      return session.refresh().pipe(
        switchMap((renewed) => {
          if (renewed) {
            return send();
          }
          void router.navigateByUrl('/connexion');
          return throwError(() => error);
        }),
      );
    }),
  );
};
