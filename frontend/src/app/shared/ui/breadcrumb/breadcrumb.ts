import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { Crumb } from '../../../core/seo/seo';

/** SEO-08 : fil d'Ariane visible, « Accueil › Location › Dakar ». */
@Component({
  selector: 'pm-breadcrumb',
  imports: [RouterLink, TranslatePipe],
  template: `
    <nav [attr.aria-label]="'breadcrumb.label' | translate">
      <ol>
        @for (crumb of crumbs(); track crumb.label) {
          <li>
            @if (crumb.path) {
              <a [routerLink]="crumb.path">{{ crumb.label }}</a>
            } @else {
              <span aria-current="page">{{ crumb.label }}</span>
            }
          </li>
        }
      </ol>
    </nav>
  `,
  styles: `
    ol {
      display: flex;
      flex-wrap: wrap;
      gap: var(--space-2);
      margin: 0;
      padding: 0;
      list-style: none;
      color: var(--ink-muted);
      font-size: 14px;
    }

    li + li::before {
      content: '›';
      margin-right: var(--space-2);
    }

    a {
      display: inline-flex;
      align-items: center;
      min-height: 32px;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Breadcrumb {
  readonly crumbs = input.required<readonly Crumb[]>();
}
