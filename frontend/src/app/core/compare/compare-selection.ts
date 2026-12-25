import { isPlatformBrowser } from '@angular/common';
import { Injectable, PLATFORM_ID, computed, inject, signal } from '@angular/core';
import { PublicListingsService } from '../../api';

export interface Compared {
  readonly id: string;
  readonly type: string;
  readonly title: string;
}

/** Ce qui s'est passé quand on a voulu ajouter un véhicule (F-CLI-18). */
export type ToggleResult = 'added' | 'removed' | 'full' | 'type';

const STORAGE_KEY = 'pm.compare';

/**
 * F-CLI-18 : les véhicules choisis pour la comparaison. Seuls l'identifiant, l'offre et le titre sont gardés dans le
 * navigateur (rien de personnel). Le nombre maximal vient du serveur (réglage) ; tant qu'il n'est pas connu, le
 * serveur reste juge. Une comparaison ne mélange jamais une location et une vente.
 */
@Injectable({ providedIn: 'root' })
export class CompareSelection {
  private readonly api = inject(PublicListingsService);
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));

  private readonly chosen = signal<readonly Compared[]>(this.restore());
  private readonly limit = signal<number | null>(null);

  readonly items = this.chosen.asReadonly();
  readonly count = computed(() => this.chosen().length);
  readonly max = this.limit.asReadonly();
  readonly full = computed(() => this.limit() !== null && this.chosen().length >= this.limit()!);
  readonly notice = signal<'full' | 'type' | null>(null);

  constructor() {
    if (this.browser) {
      this.api.getCompareLimit().subscribe({
        next: (value) => {
          this.limit.set(value.max);
          // Un plafond réduit entre deux visites : on garde les premiers choisis.
          if (this.chosen().length > value.max) {
            this.save(this.chosen().slice(0, value.max));
          }
        },
        error: () => this.limit.set(null),
      });
    }
  }

  has(id: string): boolean {
    return this.chosen().some((item) => item.id === id);
  }

  toggle(item: Compared): ToggleResult {
    this.notice.set(null);
    if (this.has(item.id)) {
      this.save(this.chosen().filter((entry) => entry.id !== item.id));
      return 'removed';
    }
    const first = this.chosen()[0];
    if (first && first.type !== item.type) {
      this.notice.set('type');
      return 'type';
    }
    if (this.full()) {
      this.notice.set('full');
      return 'full';
    }
    this.save([...this.chosen(), { id: item.id, type: item.type, title: item.title }]);
    return 'added';
  }

  remove(id: string): void {
    this.notice.set(null);
    this.save(this.chosen().filter((entry) => entry.id !== id));
  }

  clear(): void {
    this.notice.set(null);
    this.save([]);
  }

  /** Retire ce que le serveur ne connaît plus (annonce retirée) : la comparaison ne reste pas bloquée. */
  keepOnly(ids: readonly string[]): void {
    this.save(this.chosen().filter((entry) => ids.includes(entry.id)));
  }

  private save(list: readonly Compared[]): void {
    this.chosen.set(list);
    if (this.browser) {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(list));
    }
  }

  private restore(): readonly Compared[] {
    if (!isPlatformBrowser(inject(PLATFORM_ID))) {
      return [];
    }
    try {
      const raw = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '[]') as unknown;
      return Array.isArray(raw)
        ? raw
            .filter(
              (entry): entry is Compared =>
                typeof entry?.id === 'string' &&
                typeof entry?.type === 'string' &&
                typeof entry?.title === 'string',
            )
            .slice(0, 10)
        : [];
    } catch {
      return [];
    }
  }
}
