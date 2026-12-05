import { Directive, inject } from '@angular/core';
import { Field } from './field';

/** Relie un contrôle natif à son champ : identifiant, aide et erreur (ENF-06). */
@Directive({
  selector: 'input[pmInput], select[pmInput]',
  host: {
    class: 'pm-input',
    '[id]': 'field.controlId',
    '[attr.aria-describedby]': 'field.describedBy()',
    '[attr.aria-invalid]': 'field.error() ? "true" : null',
  },
})
export class FieldControl {
  protected readonly field = inject(Field);
}
