import { RESPONSE_INIT, inject } from '@angular/core';
import { Router } from '@angular/router';

export interface PageStatus {
  /** La page n'existe pas : le serveur répond 404. */
  notFound(): void;
  /** SEO-06 : l'annonce n'existe plus, le serveur répond 410. */
  gone(): void;
  /** L'adresse a changé (SEO-02) : 301 au rendu serveur, remplacement dans le navigateur. */
  moved(path: string): void;
}

export function injectPageStatus(): PageStatus {
  const response = inject(RESPONSE_INIT, { optional: true });
  const router = inject(Router);
  return {
    notFound() {
      if (response) {
        response.status = 404;
      }
    },
    gone() {
      if (response) {
        response.status = 410;
      }
    },
    moved(path) {
      if (response) {
        const headers = new Headers(response.headers);
        headers.set('Location', path);
        response.status = 301;
        response.headers = headers;
      } else {
        void router.navigateByUrl(path, { replaceUrl: true });
      }
    },
  };
}
