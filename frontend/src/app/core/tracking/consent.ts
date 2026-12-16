import { isPlatformBrowser } from '@angular/common';
import { Injectable, PLATFORM_ID, computed, inject, signal } from '@angular/core';

export interface ConsentChoice {
  /** Mesure d'audience (Google Analytics 4). */
  readonly analytics: boolean;
  /** Publicité (Meta, Google Ads). */
  readonly ads: boolean;
}

const KEY = 'pm.consent';

/**
 * 15.6 : bandeau de consentement. Mesure d'audience et publicité s'acceptent ou se refusent séparément ; tant que le
 * visiteur n'a pas répondu, aucune balise n'est chargée. Le choix reste dans le navigateur.
 */
@Injectable({ providedIn: 'root' })
export class Consent {
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));
  private readonly stored = signal<ConsentChoice | null>(this.read());

  readonly choice = this.stored.asReadonly();
  /** Faux côté serveur : le bandeau ne s'affiche qu'une fois dans le navigateur. */
  readonly pending = computed(() => this.isBrowser && this.stored() === null);

  save(choice: ConsentChoice): void {
    this.stored.set(choice);
    if (this.isBrowser) {
      localStorage.setItem(KEY, JSON.stringify(choice));
    }
  }

  acceptAll(): void {
    this.save({ analytics: true, ads: true });
  }

  refuseAll(): void {
    this.save({ analytics: false, ads: false });
  }

  private read(): ConsentChoice | null {
    if (!this.isBrowser) {
      return null;
    }
    try {
      const value = JSON.parse(
        localStorage.getItem(KEY) ?? 'null',
      ) as Partial<ConsentChoice> | null;
      return value && typeof value.analytics === 'boolean' && typeof value.ads === 'boolean'
        ? { analytics: value.analytics, ads: value.ads }
        : null;
    } catch {
      return null;
    }
  }
}
