import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { AdminReportsService, Report } from '../../api';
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
            <div class="mine__row">
              <input
                class="pm-input"
                type="text"
                maxlength="500"
                [name]="'note-' + report.id"
                [attr.aria-label]="'reports.note' | translate"
                [ngModel]="notes()[report.id]"
                (ngModelChange)="setNote(report.id, $event)"
              />
              <button
                pmButton
                variant="secondary"
                type="button"
                data-handle
                (click)="handle(report)"
              >
                {{ 'reports.handle' | translate }}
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

  protected readonly reports = signal<Report[]>([]);
  protected readonly notes = signal<Record<string, string>>({});

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.listAdminReports(true).subscribe((list) => this.reports.set(list));
  }

  protected setNote(id: string, text: string): void {
    this.notes.update((current) => ({ ...current, [id]: text }));
  }

  protected handle(report: Report): void {
    this.api
      .handleReport(report.id, { note: this.notes()[report.id] })
      .subscribe(() => this.load());
  }
}
