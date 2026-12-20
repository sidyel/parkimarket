import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { MeReportsService, ReportRequestReasonEnum, ReportRequestTargetTypeEnum } from '../api';
import { AuthSession } from '../core/auth/auth-session';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from './ui/button/button';

/** F-CLI-53 : « Signaler » une annonce, un établissement, un avis, un message ou une personne. Un motif suffit. */
@Component({
  selector: 'pm-report-button',
  imports: [Button, FormsModule, TranslatePipe],
  template: `
    @if (done()) {
      <p role="status" data-report-done>{{ 'reports.done' | translate }}</p>
    } @else if (!open()) {
      <button pmButton variant="ghost" type="button" data-report-open (click)="start()">
        {{ 'reports.open' | translate }}
      </button>
    } @else {
      <form class="report" (submit)="$event.preventDefault(); send()">
        <label for="report-reason">{{ 'reports.reason' | translate }}</label>
        <select
          id="report-reason"
          class="pm-input"
          name="reason"
          [ngModel]="reason()"
          (ngModelChange)="reason.set($event)"
        >
          @for (option of reasons; track option) {
            <option [value]="option">{{ 'reports.reasons.' + option | translate }}</option>
          }
        </select>
        <label for="report-details">{{ 'reports.details' | translate }}</label>
        <textarea
          id="report-details"
          class="pm-input"
          rows="2"
          maxlength="500"
          name="details"
          [ngModel]="details()"
          (ngModelChange)="details.set($event)"
        ></textarea>
        @if (error(); as message) {
          <p role="alert" class="report__error">{{ message }}</p>
        }
        <button pmButton variant="secondary" type="submit" data-report-send [disabled]="busy()">
          {{ 'reports.send' | translate }}
        </button>
      </form>
    }
  `,
  styles: `
    .report {
      display: grid;
      gap: var(--space-2);
      padding: var(--space-3);
      border: 1px solid var(--line);
      border-radius: var(--radius-md);
      background: var(--surface-raised);
    }
    .report__error {
      margin: 0;
      color: var(--danger);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportButton {
  readonly targetType = input.required<
    'ANNONCE' | 'PARKING' | 'AVIS' | 'MESSAGE' | 'UTILISATEUR'
  >();
  readonly targetId = input.required<string>();

  private readonly api = inject(MeReportsService);
  private readonly session = inject(AuthSession);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);

  protected readonly reasons = Object.values(ReportRequestReasonEnum);
  protected readonly open = signal(false);
  protected readonly done = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly reason = signal<string>(ReportRequestReasonEnum.Fraude);
  protected readonly details = signal('');

  protected async start(): Promise<void> {
    // Voir FavoriteButton : attendre la restauration de la connexion avant de décider.
    await this.session.ready;
    if (!this.session.signedIn()) {
      void this.router.navigate(['/connexion'], { queryParams: { retour: this.router.url } });
      return;
    }
    this.open.set(true);
  }

  protected send(): void {
    this.error.set(null);
    this.busy.set(true);
    this.api
      .createReport({
        targetType: this.targetType() as ReportRequestTargetTypeEnum,
        targetId: this.targetId(),
        reason: this.reason() as ReportRequestReasonEnum,
        details: this.details() || undefined,
      })
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.done.set(true);
        },
        error: (failure) => {
          this.busy.set(false);
          this.error.set(errorMessage(this.translate, problemCode(failure)));
        },
      });
  }
}
