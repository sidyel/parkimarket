import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminReportsService, Report } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';

/** F-ADM-22 : traiter un signalement avec une décision et une note. */
@Component({
  selector: 'pm-admin-reports',
  imports: [Button, DatePipe, FormsModule, TranslatePipe],
  styleUrl: '../../client/reservations/reservations.scss',
  template: `
    <div class="mine">
      <h1 class="heading-1">{{ 'reports.adminTitle' | translate }}</h1>
      @if (reports().length === 0) {
        <p>{{ 'reports.adminEmpty' | translate }}</p>
      }
      <ul class="mine__list">
        @for (report of reports(); track report.id) {
          <li class="mine__item" data-report>
            <strong
              >{{ 'reports.targets.' + report.targetType | translate }} ·
              {{ 'reports.reasons.' + report.reason | translate }}</strong
            >
            <span class="mine__meta">{{ report.createdAt | date: 'd MMM y, HH:mm' }}</span>
            @if (report.details) {
              <p>{{ report.details }}</p>
            }
            <input
              class="pm-input"
              type="text"
              maxlength="500"
              [name]="'note-' + report.id"
              [attr.aria-label]="'reports.note' | translate"
              [ngModel]="notes()[report.id]"
              (ngModelChange)="setNote(report.id, $event)"
            />
            <textarea
              class="pm-input"
              rows="2"
              maxlength="500"
              [name]="'warning-' + report.id"
              [attr.aria-label]="'reports.warningText' | translate"
              [placeholder]="'reports.warningText' | translate"
              [ngModel]="warnings()[report.id]"
              (ngModelChange)="setWarning(report.id, $event)"
            ></textarea>
            @if (failure(); as message) {
              <p role="alert">{{ message }}</p>
            }
            <div class="mine__row">
              <button
                pmButton
                variant="ghost"
                type="button"
                data-close
                (click)="handle(report, 'CLASSER')"
              >
                {{ 'reports.close' | translate }}
              </button>
              <button
                pmButton
                variant="secondary"
                type="button"
                data-warn
                [disabled]="!report.subjectUserId || !(warnings()[report.id] ?? '').trim()"
                (click)="handle(report, 'AVERTIR')"
              >
                {{ 'reports.warn' | translate }}
              </button>
              <button
                pmButton
                variant="secondary"
                type="button"
                data-suspend
                [disabled]="!report.subjectUserId"
                (click)="handle(report, 'SUSPENDRE')"
              >
                {{ 'reports.suspend' | translate }}
              </button>
            </div>
          </li>
        }
      </ul>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminReports {
  private readonly api = inject(AdminReportsService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);

  protected readonly reports = signal<Report[]>([]);
  protected readonly notes = signal<Record<string, string>>({});
  protected readonly warnings = signal<Record<string, string>>({});
  protected readonly failure = signal<string | null>(null);

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.listAdminReports(true).subscribe((list) => this.reports.set(list));
  }

  protected setNote(id: string, text: string): void {
    this.notes.update((current) => ({ ...current, [id]: text }));
  }

  protected setWarning(id: string, text: string): void {
    this.warnings.update((current) => ({ ...current, [id]: text }));
  }

  /** « Suspendre » enregistre la décision puis ouvre la fiche de la personne, où la suspension existe déjà. */
  protected handle(report: Report, decision: 'CLASSER' | 'AVERTIR' | 'SUSPENDRE'): void {
    this.failure.set(null);
    this.api
      .handleReport(report.id, {
        decision,
        note: this.notes()[report.id],
        warning: decision === 'AVERTIR' ? this.warnings()[report.id]?.trim() : undefined,
      })
      .subscribe({
        next: () => {
          if (decision === 'SUSPENDRE' && report.subjectUserId) {
            void this.router.navigate(['/admin/utilisateurs', report.subjectUserId]);
          } else {
            this.load();
          }
        },
        error: (error: unknown) =>
          this.failure.set(errorMessage(this.translate, problemCode(error))),
      });
  }
}
