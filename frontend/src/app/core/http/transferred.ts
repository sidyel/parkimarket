import { isPlatformServer } from '@angular/common';
import { PLATFORM_ID, TransferState, inject, makeStateKey } from '@angular/core';
import { Observable, of, tap } from 'rxjs';

/**
 * Données chargées au rendu serveur et reprises par le navigateur sans second appel. Le cache HTTP
 * d'Angular ne sert pas ici : l'API n'a pas la même adresse des deux côtés.
 */
export function injectTransferred(): <T>(key: string, request: Observable<T>) => Observable<T> {
  const state = inject(TransferState);
  const server = isPlatformServer(inject(PLATFORM_ID));
  return <T>(key: string, request: Observable<T>) => {
    const stateKey = makeStateKey<T>(key);
    if (server) {
      return request.pipe(tap((value) => state.set(stateKey, value)));
    }
    if (state.hasKey(stateKey)) {
      const value = state.get(stateKey, null as T);
      state.remove(stateKey);
      return of(value);
    }
    return request;
  };
}
