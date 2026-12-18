import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { MeReviewsService, Review } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from './ui/button/button';

/**
 * F-CLI-51, RG-40 : donner son avis sur une transaction terminée (une note de 1 à 5, commentaire facultatif), puis le
 * modifier pendant 48 h. Le seul champ obligatoire est la note.
 */
@Component({
  selector: 'pm-review-form',
  imports: [Button, FormsModule, TranslatePipe],
  template: `
    <section class="review" data-review-form>
      <h2 class="heading-3">{{ 'reviews.formTitle' | translate }}</h2>
      @if (error(); as message) {
        <p role="alert" class="review__error">{{ message }}</p>
      }
      @if (existing() && !editing()) {
        <p data-review-done>
          {{ 'reviews.yours' | translate }} <strong>{{ existing()!.rating }}/5</strong>
          @if (existing()!.comment) {
            · {{ existing()!.comment }}
          }
        </p>
        @if (existing()!.editable) {
          <button pmButton variant="ghost" type="button" data-review-edit (click)="startEdit()">
            {{ 'reviews.edit' | translate }}
          </button>
        }
      } @else {
        <div
          class="review__stars"
          role="radiogroup"
          [attr.aria-label]="'reviews.rating' | translate"
        >
          @for (star of stars; track star) {
            <button
              pmButton
              type="button"
              role="radio"
              [attr.aria-checked]="rating() === star"
              [attr.data-star]="star"
              [variant]="rating() === star ? 'primary' : 'secondary'"
              (click)="rating.set(star)"
            >
              {{ star }}
            </button>
          }
        </div>
        <label for="review-comment">{{ 'reviews.comment' | translate }}</label>
        <textarea
          id="review-comment"
          class="pm-input"
          rows="3"
          maxlength="1000"
          name="comment"
          [ngModel]="comment()"
          (ngModelChange)="comment.set($event)"
        ></textarea>
        <button
          pmButton
          variant="secondary"
          type="button"
          data-review-send
          [disabled]="!rating() || busy()"
          (click)="send()"
        >
          {{ 'reviews.send' | translate }}
        </button>
      }
    </section>
  `,
  styles: `
    .review {
      display: grid;
      gap: var(--space-3);
      padding: var(--space-4);
      border: 1px solid var(--line);
      border-radius: var(--radius-lg);
      background: var(--surface-raised);
    }
    .review__stars {
      display: flex;
      gap: var(--space-2);
    }
    .review__error {
      margin: 0;
      color: var(--danger);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReviewForm {
  readonly type = input.required<'LOCATION' | 'VENTE'>();
  readonly transactionId = input.required<string>();

  private readonly api = inject(MeReviewsService);
  private readonly translate = inject(TranslateService);

  protected readonly stars = [1, 2, 3, 4, 5];
  protected readonly rating = signal(0);
  protected readonly comment = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly editing = signal(false);
  private readonly mine = signal<readonly Review[]>([]);
  protected readonly existing = computed(
    () => this.mine().find((review) => review.transactionId === this.transactionId()) ?? null,
  );

  constructor() {
    this.api.listMyReviews().subscribe((list) => this.mine.set(list));
  }

  protected startEdit(): void {
    const review = this.existing();
    this.rating.set(review?.rating ?? 0);
    this.comment.set(review?.comment ?? '');
    this.editing.set(true);
  }

  protected send(): void {
    this.error.set(null);
    this.busy.set(true);
    const review = this.existing();
    const call = review
      ? this.api.editReview(review.id, { rating: this.rating(), comment: this.comment() })
      : this.api.createReview({
          transactionType: this.type() as never,
          transactionId: this.transactionId(),
          rating: this.rating(),
          comment: this.comment() || undefined,
        });
    call.subscribe({
      next: (saved) => {
        this.busy.set(false);
        this.editing.set(false);
        this.mine.update((list) => [saved, ...list.filter((item) => item.id !== saved.id)]);
      },
      error: (failure) => {
        this.busy.set(false);
        const code = problemCode(failure);
        const own = `reviews.errors.${code}`;
        this.error.set(
          this.translate.instant(own) !== own
            ? this.translate.instant(own)
            : errorMessage(this.translate, code),
        );
      },
    });
  }
}
