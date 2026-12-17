import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  AdminSettlementsService,
  OwnerSettlementsService,
  SettlementDocument,
  SettlementSheet,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../pipes/fcfa.pipe';
import { extensionOf, saveFile } from '../utils/save-file';

/**
 * La fiche d'un règlement : ce qu'il a soldé et ses justificatifs. L'administrateur en ajoute (F-ADM-33), le
 * propriétaire les consulte (F-PRO-63).
 */
@Component({
  selector: 'pm-settlement-sheet',
  imports: [DatePipe, FcfaPipe, RouterLink, TranslatePipe],
  template: `
    <div class="sheet">
      <a [routerLink]="admin ? '/admin/finances' : '/espace/finances'">{{
        'settlementSheet.back' | translate
      }}</a>
      <h1 class="heading-1">{{ 'settlementSheet.title' | translate }}</h1>
      @if (error(); as message) {
        <p class="sheet__error" role="alert">{{ message }}</p>
      }
      @if (data(); as s) {
        <p>
          {{ s.settlement.createdAt | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }} ·
          {{ 'finances.direction.' + s.settlement.direction | translate }} ·
          <strong>{{ s.settlement.amount | fcfa }}</strong>
          @if (s.settlement.reference) {
            · {{ s.settlement.reference }}
          }
        </p>
        @if (s.settlement.reversed) {
          <p class="sheet__muted">{{ 'finances.reversed' | translate }}</p>
        }
        @if (s.settlement.reversesSettlementId) {
          <p class="sheet__muted">{{ 'settlementSheet.reopened' | translate }}</p>
        }

        <h2 class="heading-2">{{ 'settlementSheet.lines' | translate }}</h2>
        @if (s.lines.length === 0) {
          <p class="sheet__muted">{{ 'settlementSheet.noLines' | translate }}</p>
        }
        <ul class="sheet__list" data-settled-lines>
          @for (line of s.lines; track $index) {
            <li>
              <span
                >{{ 'settlementSheet.kind.' + line.kind | translate }}
                @if (line.reference) {
                  · {{ line.reference }}
                }
              </span>
              <strong>{{ line.amount | fcfa }}</strong>
            </li>
          }
        </ul>

        <h2 class="heading-2">{{ 'settlementSheet.documents' | translate }}</h2>
        @if (s.documents.length === 0) {
          <p class="sheet__muted">{{ 'settlementSheet.noDocuments' | translate }}</p>
        }
        <ul class="sheet__list" data-settlement-documents>
          @for (document of s.documents; track document.id) {
            <li>
              <span>{{ document.createdAt | date: 'dd/MM/yyyy' : 'Africa/Dakar' }}</span>
              <button type="button" class="sheet__link" (click)="download(document)">
                {{ 'settlementSheet.download' | translate }}
              </button>
            </li>
          }
        </ul>
        @if (admin) {
          <label class="sheet__upload">
            <span>{{ 'settlementSheet.add' | translate }}</span>
            <input
              type="file"
              accept="image/jpeg,image/png,application/pdf"
              [disabled]="busy()"
              (change)="upload($event)"
            />
          </label>
        }
      } @else if (!error()) {
        <p role="status">{{ 'establishments.loading' | translate }}</p>
      }
    </div>
  `,
  styles: `
    .sheet {
      display: grid;
      gap: var(--space-3);
      max-width: 640px;
      min-width: 0;
    }

    .sheet h1,
    .sheet h2,
    .sheet p {
      margin: 0;
    }

    .sheet__muted {
      color: var(--ink-muted);
    }

    .sheet__error {
      padding: var(--space-3) var(--space-4);
      border-radius: var(--radius-md);
      background: var(--danger-soft);
      color: var(--danger);
    }

    .sheet__list {
      display: grid;
      gap: var(--space-2);
      margin: 0;
      padding: 0;
      list-style: none;
    }

    .sheet__list li {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: var(--space-2);
      padding: var(--space-2) var(--space-3);
      border: 1px solid var(--line);
      border-radius: var(--radius-md);
    }

    .sheet__link {
      min-height: 44px;
      padding: 0 var(--space-2);
      border: 0;
      background: none;
      color: inherit;
      font: inherit;
      text-decoration: underline;
      cursor: pointer;
    }

    .sheet__upload {
      display: grid;
      gap: var(--space-1);
      min-width: 0;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SettlementSheetPage {
  private readonly adminApi = inject(AdminSettlementsService);
  private readonly ownerApi = inject(OwnerSettlementsService);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute).snapshot;
  private readonly id = this.route.paramMap.get('id')!;

  protected readonly admin = this.route.data['audience'] === 'admin';
  protected readonly data = signal<SettlementSheet | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);

  constructor() {
    inject(Title).setTitle(this.translate.instant('settlementSheet.metaTitle'));
    const call = this.admin
      ? this.adminApi.getSettlementSheet(this.id)
      : this.ownerApi.getMySettlementSheet(this.id);
    call.subscribe({
      next: (found) => this.data.set(found),
      error: (failure: unknown) => this.fail(failure),
    });
  }

  protected upload(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    this.error.set(null);
    this.busy.set(true);
    this.adminApi.addSettlementDocument(this.id, file).subscribe({
      next: (found) => {
        this.busy.set(false);
        this.data.set(found);
      },
      error: (failure: unknown) => {
        this.busy.set(false);
        this.fail(failure);
      },
    });
  }

  protected download(document: SettlementDocument): void {
    this.error.set(null);
    const call = this.admin
      ? this.adminApi.downloadSettlementDocument(this.id, document.id)
      : this.ownerApi.downloadMySettlementDocument(this.id, document.id);
    call.subscribe({
      next: (file) => saveFile(file, `justificatif.${extensionOf(document.contentType)}`),
      error: () => this.error.set(this.translate.instant('settlementSheet.downloadError')),
    });
  }

  private fail(failure: unknown): void {
    this.error.set(errorMessage(this.translate, problemCode(failure)));
  }
}
