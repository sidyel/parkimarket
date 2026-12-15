import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Listing, OwnerListingsService } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { FcfaPipe } from '../shared/pipes/fcfa.pipe';
import { OwnerContext } from './owner-context';

/** F-PRO-24 : les annonces de l'établissement choisi. */
@Component({
  selector: 'pm-owner-listings',
  imports: [FcfaPipe, RouterLink, TranslatePipe],
  templateUrl: './listings.html',
  styleUrls: ['../client/establishments/establishments.scss', './vehicles.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerListings {
  private readonly api = inject(OwnerListingsService);
  private readonly translate = inject(TranslateService);
  private readonly context = inject(OwnerContext);

  protected readonly listings = signal<readonly Listing[] | null>(null);
  protected readonly failure = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('listings.metaTitle'));
    effect(() => {
      const id = this.context.selectedId();
      if (id) {
        untracked(() =>
          this.api.listListings(id).subscribe({
            next: (list) => this.listings.set(list),
            error: (error: unknown) =>
              this.failure.set(errorMessage(this.translate, problemCode(error))),
          }),
        );
      }
    });
  }
}
