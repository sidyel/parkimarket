import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { RegistrationService } from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { isPasswordAcceptable } from '../../core/validation/password';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

type FieldName = 'current' | 'next' | 'confirmation';

/** Changement de mot de passe, imposé au premier administrateur (SEC-01, SEC-02). */
@Component({
  selector: 'pm-change-password',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './change-password.html',
  styleUrl: '../../public/auth/auth.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ChangePassword {
  private readonly session = inject(AuthSession);
  private readonly translate = inject(TranslateService);

  protected readonly form = new FormGroup({
    current: new FormControl('', { nonNullable: true }),
    next: new FormControl('', { nonNullable: true }),
    confirmation: new FormControl('', { nonNullable: true }),
  });
  protected readonly required = computed(() => this.session.user()?.mustChangePassword ?? false);
  protected readonly minLength = signal<number | null>(null);
  protected readonly errors = signal<Partial<Record<FieldName, string>>>({});
  protected readonly failure = signal<string | null>(null);
  protected readonly sending = signal(false);
  protected readonly done = signal(false);

  constructor() {
    inject(Title).setTitle(this.translate.instant('password.metaTitle'));
    inject(RegistrationService)
      .getRegistrationOptions()
      .subscribe({
        next: (options) => this.minLength.set(options.passwordMinLength),
        error: () => this.minLength.set(null),
      });
  }

  protected submit(): void {
    const { current, next, confirmation } = this.form.getRawValue();
    const errors: Partial<Record<FieldName, string>> = {};
    if (!current) {
      errors.current = this.translate.instant('password.errors.current');
    }
    if (!isPasswordAcceptable(next, this.minLength())) {
      errors.next = errorMessage(this.translate, 'WEAK_PASSWORD');
    }
    if (next !== confirmation) {
      errors.confirmation = this.translate.instant('password.errors.confirmation');
    }
    this.errors.set(errors);
    this.failure.set(null);
    if (Object.keys(errors).length) {
      return;
    }
    this.sending.set(true);
    this.session.changePassword({ currentPassword: current, newPassword: next }).subscribe({
      next: () => {
        this.sending.set(false);
        this.done.set(true);
        this.form.reset();
      },
      error: (error: unknown) => this.refuse(problemCode(error)),
    });
  }

  private refuse(code: string | null): void {
    this.sending.set(false);
    const message = errorMessage(this.translate, code);
    if (code === 'CURRENT_PASSWORD_INVALID') {
      this.errors.set({ current: message });
    } else if (code === 'WEAK_PASSWORD' || code === 'PASSWORD_UNCHANGED') {
      this.errors.set({ next: message });
    } else {
      this.failure.set(message);
    }
  }
}
