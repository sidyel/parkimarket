import { isPlatformBrowser } from '@angular/common';
import { Injectable, PLATFORM_ID, inject, signal } from '@angular/core';
import { Registration } from '../../api';

const STORAGE_KEY = 'pm.pendingRegistration';

/**
 * Inscription en attente de son code (F-CLI-01). Gardée pour la durée de l'onglet afin qu'un
 * rechargement ne la perde pas ; elle ne contient ni mot de passe, ni code.
 */
@Injectable({ providedIn: 'root' })
export class PendingRegistrationStore {
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));
  private readonly data = signal<Registration | null>(this.restore());

  readonly pending = this.data.asReadonly();

  set(registration: Registration): void {
    this.data.set(registration);
    this.storage()?.setItem(STORAGE_KEY, JSON.stringify(registration));
  }

  clear(): void {
    this.data.set(null);
    this.storage()?.removeItem(STORAGE_KEY);
  }

  private restore(): Registration | null {
    try {
      return JSON.parse(this.storage()?.getItem(STORAGE_KEY) ?? 'null');
    } catch {
      return null;
    }
  }

  private storage(): Storage | null {
    return this.isBrowser ? sessionStorage : null;
  }
}
