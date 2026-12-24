import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AlertCriteria, MeSearchAlertsService } from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';

/** F-CLI-17 : enregistrer la recherche en cours pour être prévenu des nouvelles annonces (une seule personne connectée). */
@Component({
  selector: 'pm-create-alert',
  imports: [Button, RouterLink, TranslatePipe],
  template: `
    <div class="alert-box" data-create-alert>
      @if (created()) {
        <p role="status" data-alert-created>
          {{ 'alerts.created' | translate }}
          <a routerLink="/mes-alertes">{{ 'alerts.manage' | translate }}</a>
        </p>
      } @else if (session.signedIn()) {
        <button
          pmButton
          variant="secondary"
          type="button"
          data-alert-create
          [disabled]="busy()"
          (click)="create()"
        >
          {{ 'alerts.create' | translate }}
        </button>
      } @else {
        <a pmButton variant="secondary" routerLink="/connexion" data-alert-login>
          {{ 'alerts.createLogin' | translate }}
        </a>
      }
      @if (error(); as message) {
        <p role="alert">{{ message }}</p>
      }
    </div>
  `,
  styles: `
    .alert-box {
      display: grid;
      gap: var(--space-2);
      justify-items: start;
    }

    .alert-box p {
      margin: 0;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CreateAlert {
  protected readonly session = inject(AuthSession);
  private readonly api = inject(MeSearchAlertsService);
  private readonly translate = inject(TranslateService);

  readonly criteria = input.required<AlertCriteria>();

  protected readonly created = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected create(): void {
    this.error.set(null);
    this.busy.set(true);
    this.api.createSearchAlert({ criteria: this.criteria() }).subscribe({
      next: () => {
        this.busy.set(false);
        this.created.set(true);
      },
      error: (failure: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(this.translate, problemCode(failure)));
      },
    });
  }
}
