import { ChangeDetectionStrategy, Component, inject, input, output, signal } from '@angular/core';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerVehiclesService, VehicleImportResult } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';
import { saveFile } from '../shared/utils/save-file';

/**
 * F-PRO-16 : import de véhicules par fichier CSV. Le fichier modèle se télécharge ; on choisit le fichier, on voit un
 * aperçu (rien n'est créé), puis on importe les lignes valides. Les lignes refusées se téléchargent pour être
 * corrigées. Aucune donnée n'est obligatoire hors marque, modèle et immatriculation (ou châssis).
 */
@Component({
  selector: 'pm-vehicle-import',
  imports: [Button, TranslatePipe],
  template: `
    <details class="import" data-vehicle-import>
      <summary>{{ 'vehicleImport.title' | translate }}</summary>
      <div class="import__body">
        <p class="import__hint">{{ 'vehicleImport.hint' | translate }}</p>
        <div class="import__row">
          <button
            pmButton
            variant="secondary"
            size="sm"
            type="button"
            data-import-template
            (click)="template()"
          >
            {{ 'vehicleImport.template' | translate }}
          </button>
          <label class="import__file">
            <span>{{ 'vehicleImport.choose' | translate }}</span>
            <input type="file" accept=".csv,text/csv" data-import-file (change)="choose($event)" />
          </label>
        </div>

        @if (result(); as r) {
          <div class="import__result" data-import-result role="status">
            @if (r.preview) {
              <p>
                {{ 'vehicleImport.preview' | translate: { total: r.total, valid: r.valid } }}
              </p>
            } @else {
              <p data-import-done>
                {{ 'vehicleImport.done' | translate: { imported: r.imported, total: r.total } }}
              </p>
            }
            @if (r.unknownModels.length) {
              <p class="import__hint">
                {{
                  'vehicleImport.unknownModels' | translate: { models: r.unknownModels.join(', ') }
                }}
              </p>
            }
            @if (problems().length) {
              <ul class="import__errors" data-import-errors>
                @for (row of problems(); track row.line) {
                  <li>
                    {{
                      'vehicleImport.line'
                        | translate
                          : {
                              line: row.line,
                              reason: 'vehicleImport.reason.' + (row.reason ?? 'OTHER') | translate,
                            }
                    }}
                  </li>
                }
              </ul>
              <button
                pmButton
                variant="ghost"
                size="sm"
                type="button"
                data-import-errors-file
                (click)="errors()"
              >
                {{ 'vehicleImport.errorsFile' | translate }}
              </button>
            }
            @if (r.preview && r.valid > 0) {
              <button
                pmButton
                variant="primary"
                type="button"
                data-import-confirm
                [disabled]="busy()"
                (click)="run(false)"
              >
                {{ 'vehicleImport.confirm' | translate: { count: r.valid } }}
              </button>
            }
          </div>
        }
        @if (failure(); as message) {
          <p class="import__error" role="alert">{{ message }}</p>
        }
      </div>
    </details>
  `,
  styles: `
    .import {
      margin-block: var(--space-4);
      padding: var(--space-3) var(--space-4);
      border: 1px solid var(--line-strong);
      border-radius: var(--radius-lg);
      background: var(--surface-raised);
    }

    .import summary {
      cursor: pointer;
      font-weight: 600;
    }

    .import__body {
      display: grid;
      gap: var(--space-3);
      margin-top: var(--space-3);
    }

    .import__row {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: var(--space-3);
    }

    .import p,
    .import ul {
      margin: 0;
    }

    .import__hint {
      color: var(--ink-muted);
    }

    .import__errors {
      padding-left: var(--space-4);
    }

    .import__result {
      display: grid;
      gap: var(--space-2);
    }

    .import__error {
      color: var(--danger);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class VehicleImport {
  private readonly api = inject(OwnerVehiclesService);
  private readonly translate = inject(TranslateService);

  readonly parkingId = input.required<string>();
  /** Des véhicules ont été créés : la liste doit être relue. */
  readonly imported = output<void>();

  protected readonly result = signal<VehicleImportResult | null>(null);
  protected readonly busy = signal(false);
  protected readonly failure = signal<string | null>(null);
  private file: File | null = null;

  protected problems(): { line: number; reason?: string }[] {
    return (this.result()?.rows ?? []).filter((row) => row.status !== 'OK');
  }

  protected template(): void {
    this.api.downloadVehicleImportTemplate(this.parkingId()).subscribe({
      next: (text) => saveFile(csv(text), 'modele-import-vehicules.csv'),
      error: (error: unknown) => this.fail(error),
    });
  }

  protected choose(event: Event): void {
    this.file = (event.target as HTMLInputElement).files?.[0] ?? null;
    this.result.set(null);
    if (this.file) {
      this.run(true);
    }
  }

  protected run(preview: boolean): void {
    if (!this.file || this.busy()) {
      return;
    }
    this.failure.set(null);
    this.busy.set(true);
    this.api.importVehicles(this.parkingId(), this.file, preview).subscribe({
      next: (result) => {
        this.busy.set(false);
        this.result.set(result);
        if (!preview && result.imported > 0) {
          this.imported.emit();
        }
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  protected errors(): void {
    if (!this.file) {
      return;
    }
    this.api.downloadVehicleImportErrors(this.parkingId(), this.file).subscribe({
      next: (text) => saveFile(csv(text), 'lignes-refusees.csv'),
      error: (error: unknown) => this.fail(error),
    });
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}

/** Le client généré annonce un texte, mais le navigateur reçoit un fichier : les deux se gèrent. */
function csv(content: string | Blob): Blob {
  return content instanceof Blob
    ? content
    : new Blob([content], { type: 'text/csv;charset=utf-8' });
}
