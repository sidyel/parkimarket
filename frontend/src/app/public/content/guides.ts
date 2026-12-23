import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { catchError, of } from 'rxjs';
import { ContentService, PublicPageSummary } from '../../api';
import { injectTransferred } from '../../core/http/transferred';
import { Seo } from '../../core/seo/seo';

/** SEO-21 : liste des guides pratiques publiés. */
@Component({
  selector: 'pm-guides',
  imports: [RouterLink, TranslatePipe],
  template: `
    <div class="content pm-container">
      <h1 class="heading-1">{{ 'content.guides' | translate }}</h1>
      @if (guides().length) {
        <ul class="guides">
          @for (guide of guides(); track guide.slug) {
            <li>
              <a class="guides__title" [routerLink]="['/guides', guide.slug]">{{ guide.title }}</a>
              <p class="guides__excerpt">{{ guide.excerpt }}</p>
            </li>
          }
        </ul>
      } @else {
        <p>{{ 'content.noGuides' | translate }}</p>
      }
    </div>
  `,
  styleUrl: './content-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Guides {
  private readonly transferred = injectTransferred();
  private readonly pages = toSignal(
    this.transferred('pages', inject(ContentService).listPublicPages()).pipe(
      catchError(() => of<PublicPageSummary[]>([])),
    ),
    { initialValue: [] as PublicPageSummary[] },
  );

  protected readonly guides = computed(() => this.pages().filter((page) => page.kind === 'GUIDE'));

  constructor() {
    const translate = inject(TranslateService);
    inject(Seo).apply({
      template: 'content',
      vars: {
        titre: translate.instant('content.guides'),
        extrait: translate.instant('content.guidesDescription'),
      },
      path: '/guides',
      breadcrumbs: [
        { label: translate.instant('breadcrumb.home'), path: '/' },
        { label: translate.instant('content.guides') },
      ],
    });
  }
}
