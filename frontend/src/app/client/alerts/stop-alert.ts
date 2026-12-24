import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { PublicSearchAlertsService } from '../../api';
import { Button } from '../../shared/ui/button/button';

/**
 * F-CLI-17 : la page du lien « arrêter cette alerte » des messages. Sans connexion. L'alerte ne s'arrête qu'au clic :
 * un aperçu de lien ou un antivirus qui ouvre l'adresse ne supprime rien.
 */
@Component({
  selector: 'pm-stop-alert',
  imports: [Button, TranslatePipe],
  template: `
    <div class="pm-container">
      <h1 class="heading-1">{{ 'alerts.stop.title' | translate }}</h1>
      @if (done()) {
        <p role="status" data-stop-done>{{ 'alerts.stop.done' | translate }}</p>
      } @else {
        <p>{{ 'alerts.stop.hint' | translate }}</p>
        <button pmButton variant="primary" type="button" data-stop-confirm (click)="stop()">
          {{ 'alerts.stop.confirm' | translate }}
        </button>
        @if (failed()) {
          <p role="alert">{{ 'errors.generic' | translate }}</p>
        }
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StopAlert {
  private readonly api = inject(PublicSearchAlertsService);
  private readonly token = inject(ActivatedRoute).snapshot.paramMap.get('token') ?? '';

  protected readonly done = signal(false);
  protected readonly failed = signal(false);

  constructor() {
    inject(Title).setTitle(inject(TranslateService).instant('alerts.stop.metaTitle'));
  }

  protected stop(): void {
    this.failed.set(false);
    this.api.stopSearchAlert(this.token).subscribe({
      next: () => this.done.set(true),
      error: () => this.failed.set(true),
    });
  }
}
