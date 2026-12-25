import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { CompareSelection } from '../../../core/compare/compare-selection';

/** F-CLI-18 : la barre qui garde la sélection à portée sur toutes les pages publiques, utilisable dès 360 px. */
@Component({
  selector: 'pm-compare-bar',
  imports: [RouterLink, TranslatePipe],
  template: `
    @if (selection.count() > 0) {
      <div class="bar" role="region" [attr.aria-label]="'compare.bar' | translate" data-compare-bar>
        <span class="bar__text" role="status">
          {{ 'compare.selected' | translate: { count: selection.count() } }}
          @if (selection.notice(); as notice) {
            <span class="bar__notice" role="alert">
              {{ 'compare.notice.' + notice | translate: { max: selection.max() } }}
            </span>
          }
        </span>
        <span class="bar__actions">
          <button type="button" class="bar__clear" data-compare-clear (click)="selection.clear()">
            {{ 'compare.clear' | translate }}
          </button>
          <a class="bar__go" routerLink="/comparateur" data-compare-go>
            {{ 'compare.go' | translate }}
          </a>
        </span>
      </div>
    }
  `,
  styles: `
    :host {
      display: contents;
    }

    .bar {
      position: fixed;
      inset: auto 0 0;
      z-index: 40;
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: var(--space-2) var(--space-4);
      padding: var(--space-3) var(--space-4);
      border-top: 1px solid var(--line);
      background: var(--surface-raised);
      box-shadow: var(--shadow-card);
    }

    .bar__text {
      display: grid;
      gap: var(--space-1);
      color: var(--ink);
    }

    .bar__notice {
      color: var(--danger);
      font-size: 0.875rem;
    }

    .bar__actions {
      display: flex;
      gap: var(--space-2);
    }

    .bar__clear,
    .bar__go {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      min-height: 44px;
      padding: 0 var(--space-4);
      border: 1px solid var(--line);
      border-radius: var(--radius-md);
      background: var(--surface-raised);
      color: var(--ink);
      font: inherit;
      text-decoration: none;
      cursor: pointer;
    }

    .bar__go {
      border-color: var(--ink);
      background: var(--ink);
      color: var(--surface-raised);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CompareBar {
  protected readonly selection = inject(CompareSelection);
}
