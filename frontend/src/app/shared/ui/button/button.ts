import {
  ChangeDetectionStrategy,
  Component,
  booleanAttribute,
  computed,
  input,
} from '@angular/core';

export type ButtonVariant = 'accent' | 'primary' | 'secondary' | 'ghost';
export type ButtonSize = 'sm' | 'md' | 'lg';

/**
 * Bouton de la charte, posé sur un élément natif : `<button pmButton variant="accent">`.
 * La variante `accent` (terracotta) ne s'utilise qu'une fois par écran (UX-02).
 */
@Component({
  selector: 'button[pmButton], a[pmButton]',
  template: '<ng-content />',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[class]': 'classes()' },
})
export class Button {
  readonly variant = input<ButtonVariant>('primary');
  readonly size = input<ButtonSize>('md');
  readonly block = input(false, { transform: booleanAttribute });

  protected readonly classes = computed(() =>
    [
      'pm-btn',
      `pm-btn--${this.variant()}`,
      this.size() === 'md' ? '' : `pm-btn--${this.size()}`,
      this.block() ? 'pm-btn--block' : '',
    ]
      .filter(Boolean)
      .join(' '),
  );
}
