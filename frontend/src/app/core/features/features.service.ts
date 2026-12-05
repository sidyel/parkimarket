import { isPlatformServer } from '@angular/common';
import {
  Injectable,
  PLATFORM_ID,
  TransferState,
  computed,
  inject,
  makeStateKey,
  signal,
} from '@angular/core';
import { Features, FeaturesService as FeaturesApi } from '../../api';

export type FeatureName = keyof Features;
export type FeaturesStatus = 'loading' | 'ready' | 'error';

export const FEATURES_STATE_KEY = makeStateKey<Features>('features');

/**
 * Drapeaux de fonctionnalités (9.7). Tant qu'ils ne sont pas connus, tout module est considéré comme
 * désactivé ; le serveur reste de toute façon seul juge.
 */
@Injectable({ providedIn: 'root' })
export class FeaturesService {
  private readonly api = inject(FeaturesApi);
  private readonly transferState = inject(TransferState);
  private readonly isServer = isPlatformServer(inject(PLATFORM_ID));

  private readonly data = signal<Features | null>(null);
  private readonly failed = signal(false);

  readonly features = this.data.asReadonly();
  readonly status = computed<FeaturesStatus>(() => {
    if (this.data()) {
      return 'ready';
    }
    return this.failed() ? 'error' : 'loading';
  });

  constructor() {
    // Valeur obtenue au rendu serveur : pas de second appel à l'hydratation.
    const transferred = this.transferState.get(FEATURES_STATE_KEY, null);
    if (transferred) {
      this.data.set(transferred);
    } else {
      this.load();
    }
  }

  isEnabled(name: FeatureName): boolean {
    return this.data()?.[name] ?? false;
  }

  load(): void {
    this.failed.set(false);
    this.api.getFeatures('body', false, { transferCache: false }).subscribe({
      next: (features) => {
        this.data.set(features);
        if (this.isServer) {
          this.transferState.set(FEATURES_STATE_KEY, features);
        }
      },
      error: () => this.failed.set(true),
    });
  }
}
