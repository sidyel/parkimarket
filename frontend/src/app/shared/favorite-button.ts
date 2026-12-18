import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { MeFavoritesService } from '../api';
import { AuthSession } from '../core/auth/auth-session';
import { Tracking } from '../core/tracking/tracking';
import { Button } from './ui/button/button';

/** F-CLI-16 : mettre l'annonce de côté d'un clic ; l'événement `add_to_wishlist` est envoyé à l'ajout (15.4). */
@Component({
  selector: 'pm-favorite-button',
  imports: [Button, TranslatePipe],
  template: `
    <button
      pmButton
      variant="ghost"
      type="button"
      data-favorite
      [attr.aria-pressed]="on()"
      (click)="toggle()"
    >
      {{ (on() ? 'favorites.remove' : 'favorites.add') | translate }}
    </button>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FavoriteButton {
  readonly listingId = input.required<string>();

  private readonly api = inject(MeFavoritesService);
  private readonly session = inject(AuthSession);
  private readonly router = inject(Router);
  private readonly tracking = inject(Tracking);

  protected readonly on = signal(false);

  constructor() {
    effect(() => {
      if (this.session.signedIn()) {
        this.api
          .listMyFavorites()
          .subscribe((list) =>
            this.on.set(list.some((item) => item.listingId === this.listingId())),
          );
      }
    });
  }

  protected toggle(): void {
    if (!this.session.signedIn()) {
      void this.router.navigate(['/connexion'], { queryParams: { retour: this.router.url } });
      return;
    }
    const id = this.listingId();
    if (this.on()) {
      this.api.removeFavorite(id).subscribe(() => this.on.set(false));
    } else {
      this.api.addFavorite(id).subscribe(() => {
        this.on.set(true);
        this.tracking.event('add_to_wishlist', { listing_id: id }, `wishlist-${id}`);
      });
    }
  }
}
