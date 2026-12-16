import { computed, inject, Injectable, signal } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { OwnerWorkspaceService, WorkspaceParking } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';

/**
 * Établissement choisi dans l'espace, commun à ses écrans. La liste réunit ceux que la personne possède et ceux
 * qu'elle gère (F-PRO-04) ; `owner` dit lequel des deux.
 */
@Injectable({ providedIn: 'root' })
export class OwnerContext {
  private readonly api = inject(OwnerWorkspaceService);
  private readonly translate = inject(TranslateService);

  readonly items = signal<readonly WorkspaceParking[] | null>(null);
  readonly selectedId = signal<string | null>(null);
  readonly current = computed(
    () => this.items()?.find((item) => item.id === this.selectedId()) ?? null,
  );
  readonly failure = signal<string | null>(null);
  private loading: Promise<void> | null = null;

  load(): Promise<void> {
    this.failure.set(null);
    this.loading = new Promise((done) =>
      this.api.listWorkspaceParkings().subscribe({
        next: (list) => {
          this.items.set(list);
          if (!list.some((item) => item.id === this.selectedId())) {
            this.selectedId.set(list[0]?.id ?? null);
          }
          done();
        },
        // Ni propriétaire ni gestionnaire : aucun établissement.
        error: (error: unknown) => {
          const code = problemCode(error);
          if (code === 'FORBIDDEN') {
            this.items.set([]);
          } else {
            this.failure.set(errorMessage(this.translate, code));
          }
          done();
        },
      }),
    );
    return this.loading;
  }

  /** Attend la liste si elle n'est pas encore arrivée. */
  ready(): Promise<void> {
    return this.loading ?? this.load();
  }

  update(updated: { id: string; name: string }): void {
    this.items.update(
      (list) =>
        list?.map((item) => (item.id === updated.id ? { ...item, name: updated.name } : item)) ??
        null,
    );
  }
}
