import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { FavoriteItem, MeFavoritesService } from '../../api';
import { Button } from '../../shared/ui/button/button';

/** F-CLI-16 : mes favoris. */
@Component({
  selector: 'pm-my-favorites',
  imports: [Button, RouterLink, TranslatePipe],
  styleUrl: '../reservations/reservations.scss',
  template: `
    <div class="mine pm-container">
      <h1 class="heading-1">{{ 'favorites.title' | translate }}</h1>
      @if (items().length === 0) {
        <p>{{ 'favorites.empty' | translate }}</p>
        <a routerLink="/voiture-a-vendre">{{ 'sales.mine.seeCars' | translate }}</a>
      }
      <ul class="mine__list">
        @for (item of items(); track item.listingId) {
          <li class="mine__item" data-favorite-item>
            <a class="mine__title" [routerLink]="item.path">{{ item.title }}</a>
            <button pmButton variant="ghost" type="button" (click)="remove(item)">
              {{ 'favorites.remove' | translate }}
            </button>
          </li>
        }
      </ul>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MyFavorites {
  private readonly api = inject(MeFavoritesService);

  protected readonly items = signal<FavoriteItem[]>([]);

  constructor() {
    inject(Title).setTitle(inject(TranslateService).instant('favorites.metaTitle'));
    this.api.listMyFavorites().subscribe((list) => this.items.set(list));
  }

  protected remove(item: FavoriteItem): void {
    this.api
      .removeFavorite(item.listingId)
      .subscribe(() => this.items.update((list) => list.filter((entry) => entry !== item)));
  }
}
