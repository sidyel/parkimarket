import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { LucideCircleAlert } from '@lucide/angular';
import { FieldIdGenerator } from './field-id-generator';

/**
 * Champ avec libellé toujours visible, aide, erreur et suffixe. Le contrôle est projeté avec
 * `pmInput`, ce qui le laisse compatible avec les formulaires Angular. Les textes reçus sont déjà
 * traduits (ENF-09).
 */
@Component({
  selector: 'pm-field',
  imports: [LucideCircleAlert],
  templateUrl: './field.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'pm-field', '[class.pm-field--error]': '!!error()' },
})
export class Field {
  readonly label = input.required<string>();
  readonly hint = input<string>();
  readonly error = input<string | null>();
  readonly suffix = input<string>();

  readonly controlId = inject(FieldIdGenerator).next();
  readonly messageId = `${this.controlId}-message`;

  readonly describedBy = computed(() => (this.error() || this.hint() ? this.messageId : null));
}
