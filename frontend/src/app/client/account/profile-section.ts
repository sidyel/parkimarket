import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { MeService, ProfileOptions } from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

type FieldName = 'firstName' | 'lastName' | 'birthDate';

/** Identité, adresse, ville, date de naissance et langue préférée (F-CLI-04). */
@Component({
  selector: 'pm-profile-section',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, TranslatePipe],
  templateUrl: './profile-section.html',
  styleUrls: ['../../public/auth/auth.scss', './account.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProfileSection {
  private readonly api = inject(MeService);
  private readonly session = inject(AuthSession);
  private readonly translate = inject(TranslateService);

  readonly options = input<ProfileOptions | null>(null);

  protected readonly form = this.filledForm();
  protected readonly errors = signal<Partial<Record<FieldName, string>>>({});
  protected readonly failure = signal<string | null>(null);
  protected readonly saved = signal(false);
  protected readonly busy = signal(false);

  protected submit(): void {
    const value = this.form.getRawValue();
    const errors: Partial<Record<FieldName, string>> = {};
    for (const name of ['firstName', 'lastName'] as const) {
      if (!value[name].trim()) {
        errors[name] = this.translate.instant(`register.errors.${name}`);
      }
    }
    this.errors.set(errors);
    this.failure.set(null);
    this.saved.set(false);
    if (Object.keys(errors).length) {
      return;
    }
    this.busy.set(true);
    this.api.updateMe({ ...value, birthDate: value.birthDate || undefined }).subscribe({
      next: (user) => {
        this.busy.set(false);
        this.saved.set(true);
        this.session.update(user);
      },
      error: (error: unknown) => {
        this.busy.set(false);
        const code = problemCode(error);
        const message = errorMessage(this.translate, code);
        if (code === 'INVALID_BIRTH_DATE') {
          this.errors.set({ birthDate: message });
        } else {
          this.failure.set(message);
        }
      },
    });
  }

  private filledForm() {
    const user = this.session.user();
    const text = (value: string | undefined) => new FormControl(value ?? '', { nonNullable: true });
    return new FormGroup({
      firstName: text(user?.firstName),
      lastName: text(user?.lastName),
      address: text(user?.address),
      city: text(user?.city),
      birthDate: text(user?.birthDate),
      locale: text(user?.locale),
    });
  }
}
