import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { OwnerReviewsService, Review } from '../api';
import { Button } from '../shared/ui/button/button';
import { OwnerContext } from './owner-context';

/** F-PRO-60 : les avis reçus par l'établissement, et sa réponse. */
@Component({
  selector: 'pm-owner-reviews',
  imports: [Button, DatePipe, FormsModule, TranslatePipe],
  styleUrl: '../client/reservations/reservations.scss',
  template: `
    <div class="mine">
      <h1 class="heading-1">{{ 'reviews.ownerTitle' | translate }}</h1>
      @if (reviews().length === 0) {
        <p>{{ 'reviews.ownerEmpty' | translate }}</p>
      }
      <ul class="mine__list">
        @for (review of reviews(); track review.id) {
          <li class="mine__item" data-review>
            <div class="mine__row">
              <strong>{{ review.author }} · {{ review.rating }}/5</strong>
              <span class="mine__meta">{{ review.createdAt | date: 'd MMM y' }}</span>
            </div>
            @if (review.comment) {
              <p>{{ review.comment }}</p>
            }
            @if (review.hidden) {
              <p class="mine__meta">{{ 'reviews.hiddenByAdmin' | translate }}</p>
            }
            @if (review.ownerReply) {
              <p class="mine__meta">
                {{ 'reviews.ownerReply' | translate }} {{ review.ownerReply }}
              </p>
            }
            <div class="mine__row">
              <input
                class="pm-input"
                type="text"
                maxlength="1000"
                [name]="'reply-' + review.id"
                [attr.aria-label]="'reviews.replyLabel' | translate"
                [ngModel]="replies()[review.id]"
                (ngModelChange)="setReply(review.id, $event)"
              />
              <button pmButton variant="secondary" type="button" data-reply (click)="reply(review)">
                {{ 'reviews.reply' | translate }}
              </button>
            </div>
          </li>
        }
      </ul>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerReviews {
  private readonly api = inject(OwnerReviewsService);
  private readonly context = inject(OwnerContext);

  protected readonly reviews = signal<Review[]>([]);
  protected readonly replies = signal<Record<string, string>>({});
  private readonly parking = computed(() => this.context.selectedId());

  constructor() {
    effect(() => {
      const id = this.parking();
      if (id) {
        this.api.listParkingReviews(id).subscribe((list) => this.reviews.set(list));
      }
    });
  }

  protected setReply(id: string, text: string): void {
    this.replies.update((current) => ({ ...current, [id]: text }));
  }

  protected reply(review: Review): void {
    const text = this.replies()[review.id];
    if (!text?.trim()) {
      return;
    }
    this.api.replyToReview(this.parking() ?? '', review.id, { text }).subscribe((saved) => {
      this.reviews.update((list) => list.map((item) => (item.id === saved.id ? saved : item)));
      this.setReply(review.id, '');
    });
  }
}
