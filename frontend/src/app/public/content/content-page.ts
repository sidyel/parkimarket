import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { catchError, combineLatest, map, of, startWith, switchMap, tap } from 'rxjs';
import { ContentService, PublicPage } from '../../api';
import { injectPageStatus } from '../../core/http/page-status';
import { injectTransferred } from '../../core/http/transferred';
import { Seo } from '../../core/seo/seo';
import { Breadcrumb } from '../../shared/ui/breadcrumb/breadcrumb';

interface State {
  readonly page: PublicPage | null;
  readonly missing: boolean;
}

/** F-ADM-51, SEO-21 : CGU, CGV, confidentialité, FAQ, à propos, contact et guides, rendus côté serveur. */
@Component({
  selector: 'pm-content-page',
  imports: [Breadcrumb, RouterLink, TranslatePipe],
  templateUrl: './content-page.html',
  styleUrl: './content-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ContentPage {
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(ContentService);
  private readonly seo = inject(Seo);
  private readonly translate = inject(TranslateService);
  private readonly status = injectPageStatus();
  private readonly transferred = injectTransferred();

  private readonly state = toSignal(
    combineLatest([this.route.data, this.route.paramMap]).pipe(
      map(([data, params]) => (data['slug'] as string | undefined) ?? params.get('slug') ?? ''),
      switchMap((slug) =>
        this.transferred(`page:${slug}`, this.api.getPublicPage(slug)).pipe(
          tap((page) => this.describe(page)),
          map((page): State => ({ page, missing: false })),
          catchError(() => {
            this.status.notFound();
            this.seo.hide();
            return of<State>({ page: null, missing: true });
          }),
          startWith<State>({ page: null, missing: false }),
        ),
      ),
    ),
    { initialValue: { page: null, missing: false } as State },
  );

  protected readonly page = computed(() => this.state().page);
  protected readonly missing = computed(() => this.state().missing);
  protected readonly crumbs = computed(() => {
    const page = this.page();
    if (!page) {
      return [];
    }
    const home = { label: this.translate.instant('breadcrumb.home'), path: '/' };
    return page.kind === 'GUIDE'
      ? [
          home,
          { label: this.translate.instant('content.guides'), path: '/guides' },
          { label: page.title },
        ]
      : [home, { label: page.title }];
  });

  /** SEO-03 : modèle « content » ; la description est le début du texte. */
  private describe(page: PublicPage): void {
    this.seo.apply({
      template: 'content',
      vars: { titre: page.title, extrait: page.excerpt },
      path: page.kind === 'GUIDE' ? `/guides/${page.slug}` : `/${page.slug}`,
      breadcrumbs: [
        { label: this.translate.instant('breadcrumb.home'), path: '/' },
        { label: page.title },
      ],
      jsonLd:
        page.kind === 'GUIDE'
          ? [
              {
                '@type': 'Article',
                headline: page.title,
                description: page.excerpt,
                dateModified: page.updatedAt,
              },
            ]
          : [],
    });
  }
}
