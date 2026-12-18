import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { AdminReviewsService, Review } from '../../api';
import { Button } from '../../shared/ui/button/button';

/** F-ADM-21 : masquer un avis abusif, avec motif, ou le rétablir. */
@Component({
  selector: 'pm-admin-reviews',
  imports: [Button, DatePipe, FormsModule, TranslatePipe],
  styleUrl: '../../client/reservations/reservations.scss',
  template: `
    <div class="mine">
      <h1 class="heading-1">{{ 'reviews.adminTitle' | translate }}</h1>
      <div class="mine__row">
        <button
          pmButton
          [variant]="hidden() ? 'secondary' : 'primary'"
          type="button"
          (click)="show(false)"
        >
          {{ 'reviews.visible' | translate }}
        </button>
        <button
          pmButton
          [variant]="hidden() ? 'primary' : 'secondary'"
          type="button"
          data-hidden-tab
          (click)="show(true)"
        >
          {{ 'reviews.hidden' | translate }}
        </button>
      </div>
      <ul class="mine__list">
        @for (review of reviews(); track review.id) {
          <li class="mine__item" data-review>
            <strong>{{ review.author }} · {{ review.rating }}/5</strong>
            <span class="mine__meta">{{ review.createdAt | date: 'd MMM y' }}</span>
            @if (review.comment) {
              <p>{{ review.comment }}</p>
            }
            @if (review.hidden) {
              <p class="mine__meta">{{ review.hiddenReason }}</p>
              <button pmButton variant="secondary" type="button" (click)="unhide(review)">
                {{ 'reviews.unhide' | translate }}
              </button>
            } @else {
              <div class="mine__row">
                <input
                  class="pm-input"
                  type="text"
                  maxlength="300"
                  [name]="'reason-' + review.id"
                  [attr.aria-label]="'reviews.reason' | translate"
                  [ngModel]="reasons()[review.id]"
                  (ngModelChange)="setReason(review.id, $event)"
                />
                <button pmButton variant="secondary" type="button" data-hide (click)="hide(review)">
                  {{ 'reviews.hide' | translate }}
                </button>
              </div>
            }
          </li>
        }
      </ul>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminReviews {
  private readonly api = inject(AdminReviewsService);

  protected readonly reviews = signal<Review[]>([]);
  protected readonly hidden = signal(false);
  protected readonly reasons = signal<Record<string, string>>({});

  constructor() {
    this.show(false);
  }

  protected show(hidden: boolean): void {
    this.hidden.set(hidden);
    this.api.listAdminReviews(hidden).subscribe((list) => this.reviews.set(list));
  }

  protected setReason(id: string, text: string): void {
    this.reasons.update((current) => ({ ...current, [id]: text }));
  }

  protected hide(review: Review): void {
    const reason = this.reasons()[review.id]?.trim();
    if (reason) {
      this.api.hideReview(review.id, { reason }).subscribe(() => this.show(this.hidden()));
    }
  }

  protected unhide(review: Review): void {
    this.api.unhideReview(review.id).subscribe(() => this.show(this.hidden()));
  }
}
