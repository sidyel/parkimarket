import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { MeConversationsService } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';

/**
 * « Contacter » depuis une annonce (`?annonce=`) ou une réservation (`?reservation=`) : ouvre la conversation
 * existante avec cet établissement, ou la crée, puis garde ce contexte pour le prochain message (F-CLI-30, F-CLI-52).
 */
@Component({
  selector: 'pm-new-conversation',
  imports: [RouterLink, TranslatePipe],
  template: `
    <div class="pm-container" style="padding-block: var(--space-12)">
      @if (failure(); as message) {
        <p role="alert">{{ message }}</p>
        <a routerLink="/mes-messages">{{ 'messages.back' | translate }}</a>
      } @else {
        <p role="status">{{ 'messages.opening' | translate }}</p>
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class NewConversation {
  private readonly translate = inject(TranslateService);
  protected readonly failure = signal<string | null>(null);

  constructor() {
    const query = inject(ActivatedRoute).snapshot.queryParamMap;
    const listingId = query.get('annonce') ?? undefined;
    const reservationId = query.get('reservation') ?? undefined;
    const router = inject(Router);
    inject(MeConversationsService)
      .openMyConversation({ listingId, reservationId })
      .subscribe({
        next: (opened) =>
          router.navigate(['/mes-messages', opened.id], {
            queryParams: { annonce: listingId, reservation: reservationId },
            replaceUrl: true,
          }),
        error: (error: unknown) =>
          this.failure.set(errorMessage(this.translate, problemCode(error))),
      });
  }
}
