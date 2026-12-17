import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerConversationsService } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { OwnerContext } from './owner-context';

/** « Écrire au client » depuis une réservation de l'établissement (`?reservation=`), F-CLI-52. */
@Component({
  selector: 'pm-owner-new-conversation',
  imports: [RouterLink, TranslatePipe],
  template: `
    <div class="pm-container" style="padding-block: var(--space-12)">
      @if (failure(); as message) {
        <p role="alert">{{ message }}</p>
        <a routerLink="/espace/messages">{{ 'messages.back' | translate }}</a>
      } @else {
        <p role="status">{{ 'messages.opening' | translate }}</p>
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerNewConversation {
  private readonly api = inject(OwnerConversationsService);
  private readonly context = inject(OwnerContext);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly reservationId = inject(ActivatedRoute).snapshot.queryParamMap.get('reservation');
  private started = false;

  protected readonly failure = signal<string | null>(null);

  constructor() {
    effect(() => {
      const parking = this.context.selectedId();
      if (parking && this.reservationId && !this.started) {
        this.started = true;
        untracked(() => this.open(parking, this.reservationId!));
      }
    });
  }

  private open(parking: string, reservationId: string): void {
    this.api.openParkingConversation(parking, { reservationId }).subscribe({
      next: (opened) =>
        this.router.navigate(['/espace/messages', opened.id], {
          queryParams: { reservation: reservationId },
          replaceUrl: true,
        }),
      error: (error: unknown) => this.failure.set(errorMessage(this.translate, problemCode(error))),
    });
  }
}
