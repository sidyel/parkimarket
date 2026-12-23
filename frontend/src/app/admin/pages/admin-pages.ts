import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminPage, ContentService } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';

/** F-ADM-51 : liste des pages de contenu et des guides. */
@Component({
  selector: 'pm-admin-pages',
  imports: [RouterLink, TranslatePipe],
  template: `
    <section class="users" aria-labelledby="pages-title">
      <h1 id="pages-title" class="users__title">{{ 'admin.pages.title' | translate }}</h1>
      <p class="users__detail">{{ 'admin.pages.hint' | translate }}</p>
      @if (failure()) {
        <p class="users__alert" role="alert">{{ failure() }}</p>
      }
      <a class="pm-btn pm-btn--primary pm-btn--md" routerLink="/admin/pages/nouveau" data-new>{{
        'admin.pages.newGuide' | translate
      }}</a>
      <ul class="users__panel" data-pages>
        @for (page of pages(); track page.id) {
          <li>
            <a [routerLink]="['/admin/pages', page.id]">{{ page.title }}</a>
            <span>
              {{ 'admin.pages.kind.' + page.kind | translate }} ·
              {{ (page.published ? 'admin.pages.published' : 'admin.pages.draft') | translate }}
            </span>
          </li>
        }
      </ul>
    </section>
  `,
  styleUrl: '../users/users.scss',
  styles: `
    ul {
      list-style: none;
      display: flex;
      flex-direction: column;
      gap: var(--space-3);
    }
    li {
      display: flex;
      justify-content: space-between;
      gap: var(--space-3);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminPages {
  private readonly translate = inject(TranslateService);

  protected readonly pages = signal<readonly AdminPage[]>([]);
  protected readonly failure = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('admin.pages.metaTitle'));
    inject(ContentService)
      .listAdminPages()
      .subscribe({
        next: (pages) => this.pages.set(pages),
        error: (error: unknown) =>
          this.failure.set(errorMessage(this.translate, problemCode(error))),
      });
  }
}
