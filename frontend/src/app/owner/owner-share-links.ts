import { ChangeDetectionStrategy, Component, effect, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerShareLinksService, ShareLinksOfListing } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { OwnerContext } from './owner-context';

/** MKT-15 : liens UTM prêts à copier pour Facebook, Instagram et les statuts WhatsApp. */
@Component({
  selector: 'pm-owner-share-links',
  imports: [TranslatePipe],
  template: `
    <section class="ov" aria-labelledby="links-title">
      <h1 id="links-title" class="heading-1">{{ 'ownerLinks.title' | translate }}</h1>
      <p>{{ 'ownerLinks.intro' | translate }}</p>
      @if (error(); as message) {
        <p class="ov__error" role="alert">{{ message }}</p>
      }
      @if (items(); as list) {
        @if (list.length === 0) {
          <p data-links-empty>{{ 'ownerLinks.empty' | translate }}</p>
        }
        @for (item of list; track item.listingId) {
          <article class="links__item" data-links-listing>
            <h2 class="heading-3">{{ item.title }}</h2>
            @for (link of item.links; track link.channel) {
              <div class="links__row">
                <span class="links__label">{{ link.label }}</span>
                <input
                  class="links__url"
                  type="text"
                  readonly
                  [value]="link.url"
                  [attr.aria-label]="link.label"
                />
                <button type="button" class="links__copy" data-links-copy (click)="copy(link.url)">
                  {{
                    (copied() === link.url ? 'ownerLinks.copied' : 'ownerLinks.copy') | translate
                  }}
                </button>
              </div>
            }
          </article>
        }
      }
    </section>
  `,
  styles: `
    .links__item {
      display: grid;
      gap: var(--space-2);
      margin-block: var(--space-4);
      padding: var(--space-4);
      border: 1px solid var(--line);
      border-radius: var(--radius-lg);
      background: var(--surface-raised);
    }

    .links__row {
      display: grid;
      grid-template-columns: 1fr auto;
      gap: var(--space-2);
    }

    .links__label {
      grid-column: 1 / -1;
      font-weight: 600;
    }

    .links__url {
      min-width: 0;
      min-height: 44px;
      padding: 0 var(--space-3);
      border: 1px solid var(--line);
      border-radius: var(--radius-md);
      background: var(--surface);
      color: var(--ink);
      font: inherit;
    }

    .links__copy {
      min-height: 44px;
      padding: 0 var(--space-4);
      border: 1px solid var(--line);
      border-radius: var(--radius-md);
      background: var(--surface-raised);
      color: var(--ink);
      font: inherit;
      cursor: pointer;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerShareLinks {
  private readonly api = inject(OwnerShareLinksService);
  private readonly context = inject(OwnerContext);
  private readonly translate = inject(TranslateService);

  protected readonly items = signal<ShareLinksOfListing[] | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly copied = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('ownerLinks.metaTitle'));
    effect(() => {
      const id = this.context.selectedId();
      // Les liens d'un autre établissement ne restent jamais à l'écran.
      this.items.set(null);
      if (!id) {
        return;
      }
      this.api.listShareLinks(id).subscribe({
        next: (list) => this.items.set(list),
        error: (failure: unknown) =>
          this.error.set(errorMessage(this.translate, problemCode(failure))),
      });
    });
  }

  protected copy(url: string): void {
    void navigator.clipboard?.writeText(url).then(() => this.copied.set(url));
  }
}
