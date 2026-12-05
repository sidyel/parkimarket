import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

export type BadgeVariant =
  'verified' | 'import' | 'featured' | 'promo' | 'pending' | 'danger' | 'neutral' | 'on-photo';

/** Pastille de confiance, d'origine ou d'état. Un état porte toujours un mot (UX-09). */
@Component({
  selector: 'pm-badge',
  template: '<ng-content />',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[class]': 'classes()' },
})
export class Badge {
  readonly variant = input<BadgeVariant>('neutral');

  protected readonly classes = computed(() => `pm-badge pm-badge--${this.variant()}`);
}
