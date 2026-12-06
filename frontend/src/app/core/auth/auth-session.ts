import { isPlatformBrowser } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, PLATFORM_ID, computed, inject, signal } from '@angular/core';
import {
  Observable,
  catchError,
  defer,
  finalize,
  firstValueFrom,
  map,
  of,
  shareReplay,
  tap,
} from 'rxjs';
import { AuthService, ChangePasswordRequest, Me, Session } from '../../api';

/** Indique qu'un cookie de renouvellement existe sans doute ; ce n'est pas un secret. */
export const SESSION_FLAG = 'pm.session';
const REFRESH_LOCK = 'pm-refresh';

export type Role = `${Me['roles'][number]}`;

/**
 * Connexion en cours (F-CLI-02). Le jeton d'accès ne vit qu'en mémoire ; le renouvellement repose
 * sur un cookie illisible par JavaScript (11.1). Ces informations ne servent qu'à l'affichage : le
 * serveur reste seul juge (SEC-03).
 */
@Injectable({ providedIn: 'root' })
export class AuthSession {
  private readonly api = inject(AuthService);
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));

  private readonly current = signal<Me | null>(null);
  private token: string | null = null;
  private refreshing: Observable<boolean> | null = null;

  readonly user = this.current.asReadonly();
  readonly signedIn = computed(() => this.current() !== null);

  /** Résolue quand une connexion antérieure a été retrouvée, ou écartée. */
  readonly ready: Promise<boolean> =
    this.isBrowser && localStorage.getItem(SESSION_FLAG)
      ? firstValueFrom(this.refresh())
      : Promise.resolve(false);

  accessToken(): string | null {
    return this.token;
  }

  hasRole(role: Role): boolean {
    const roles: readonly string[] = this.current()?.roles ?? [];
    return roles.includes(role) || (role === 'ADMIN' && roles.includes('SUPER_ADMIN'));
  }

  login(identifier: string, password: string): Observable<Session> {
    return this.api.login({ identifier, password }).pipe(tap((session) => this.start(session)));
  }

  changePassword(request: ChangePasswordRequest): Observable<Session> {
    return this.api.changePassword(request).pipe(tap((session) => this.start(session)));
  }

  /** Compte modifié par son titulaire. */
  update(user: Me): void {
    this.current.set(user);
  }

  logout(): Observable<void> {
    return this.api.logout().pipe(
      catchError(() => of(undefined)),
      map(() => undefined),
      tap(() => this.end()),
    );
  }

  /**
   * Renouvelle les jetons. Un seul appel à la fois, y compris entre onglets : présenter deux fois le
   * même cookie serait pris pour une copie et fermerait la connexion (SEC-02).
   */
  refresh(): Observable<boolean> {
    this.refreshing ??= defer(() =>
      this.exclusively(() => firstValueFrom(this.api.refresh())),
    ).pipe(
      tap((session) => this.start(session)),
      map(() => true),
      catchError((error: unknown) => {
        // Panne réseau : la connexion sera retentée plus tard.
        if (error instanceof HttpErrorResponse && (error.status === 401 || error.status === 403)) {
          this.end();
        }
        return of(false);
      }),
      finalize(() => (this.refreshing = null)),
      shareReplay(1),
    );
    return this.refreshing;
  }

  private exclusively<T>(task: () => Promise<T>): Promise<T> {
    const locks = this.isBrowser ? navigator.locks : undefined;
    return locks ? (locks.request(REFRESH_LOCK, task) as Promise<T>) : task();
  }

  private start(session: Session): void {
    this.token = session.accessToken;
    this.current.set(session.user);
    if (this.isBrowser) {
      localStorage.setItem(SESSION_FLAG, '1');
    }
  }

  private end(): void {
    this.token = null;
    this.current.set(null);
    if (this.isBrowser) {
      localStorage.removeItem(SESSION_FLAG);
    }
  }
}
