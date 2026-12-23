import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerParkingsService } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';
import { Field } from '../shared/ui/field/field';
import { FieldControl } from '../shared/ui/field/field-control';
import { OwnerContext } from './owner-context';

/** F-CLI-06 : « Fermer mon établissement », avec les mêmes refus que la suppression du compte. */
@Component({
  selector: 'pm-close-establishment',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, TranslatePipe],
  templateUrl: './close-establishment.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CloseEstablishment {
  private readonly api = inject(OwnerParkingsService);
  private readonly context = inject(OwnerContext);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);

  readonly parkingId = input.required<string>();
  readonly name = input.required<string>();

  protected readonly open = signal(false);
  protected readonly reasons = signal<readonly string[] | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly form = new FormGroup({
    confirmName: new FormControl('', { nonNullable: true }),
  });

  protected start(): void {
    this.open.set(true);
    this.failure.set(null);
    this.api.checkEstablishmentClosure(this.parkingId()).subscribe({
      next: (check) => this.reasons.set(check.reasons),
      error: (error: unknown) => this.fail(error),
    });
  }

  protected cancel(): void {
    this.open.set(false);
    this.reasons.set(null);
    this.form.reset();
  }

  protected confirm(): void {
    const confirmName = this.form.controls.confirmName.value;
    if (!confirmName || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.failure.set(null);
    this.api.closeEstablishment(this.parkingId(), { confirmName }).subscribe({
      next: async () => {
        await this.context.load();
        void this.router.navigateByUrl('/mon-compte');
      },
      error: (error: unknown) => {
        this.busy.set(false);
        if (problemCode(error) === 'ESTABLISHMENT_NOT_CLOSABLE') {
          this.start();
          return;
        }
        this.fail(error);
      },
    });
  }

  private fail(error: unknown): void {
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
