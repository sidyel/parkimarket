import { computed, inject, Injectable, signal } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { Establishment, OwnerParkingsService } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';

/** Établissement choisi dans l'espace propriétaire, commun à ses écrans. */
@Injectable({ providedIn: 'root' })
export class OwnerContext {
  private readonly api = inject(OwnerParkingsService);
  private readonly translate = inject(TranslateService);

  readonly items = signal<readonly Establishment[] | null>(null);
  readonly selectedId = signal<string | null>(null);
  readonly current = computed(
    () => this.items()?.find((item) => item.id === this.selectedId()) ?? null,
  );
  readonly failure = signal<string | null>(null);

  load(): void {
    this.failure.set(null);
    this.api.listOwnerParkings().subscribe({
      next: (list) => {
        this.items.set(list);
        if (!list.some((item) => item.id === this.selectedId())) {
          this.selectedId.set(list[0]?.id ?? null);
        }
      },
      // Sans rôle de propriétaire : aucun établissement validé.
      error: (error: unknown) => {
        const code = problemCode(error);
        if (code === 'FORBIDDEN') {
          this.items.set([]);
        } else {
          this.failure.set(errorMessage(this.translate, code));
        }
      },
    });
  }

  update(updated: Establishment): void {
    this.items.update((list) => list!.map((item) => (item.id === updated.id ? updated : item)));
  }
}
