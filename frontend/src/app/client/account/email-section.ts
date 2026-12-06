import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { EmailService } from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

type FieldName = 'email' | 'password' | 'code';
type Step = 'closed' | 'address' | 'code';

/** Adresse e-mail : appliquée seulement après le code reçu à la nouvelle adresse (F-CLI-04). */
@Component({
  selector: 'pm-email-section',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, TranslatePipe],
  templateUrl: './email-section.html',
  styleUrls: ['../../public/auth/auth.scss', './account.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EmailSection {
  private readonly api = inject(EmailService);
  private readonly session = inject(AuthSession);
  private readonly translate = inject(TranslateService);

  protected readonly user = this.session.user;
  protected readonly addressForm = new FormGroup({
    email: new FormControl('', { nonNullable: true }),
    password: new FormControl('', { nonNullable: true }),
  });
  protected readonly codeForm = new FormGroup({
    code: new FormControl('', { nonNullable: true }),
  });
  protected readonly step = signal<Step>('closed');
  protected readonly errors = signal<Partial<Record<FieldName, string>>>({});
  protected readonly failure = signal<string | null>(null);
  protected readonly saved = signal(false);
  protected readonly busy = signal(false);
  protected readonly target = signal('');

  protected open(): void {
    const user = this.user();
    this.addressForm.reset({ email: user?.emailVerified ? '' : (user?.email ?? '') });
    this.clearMessages();
    this.step.set('address');
  }

  protected close(): void {
    this.clearMessages();
    this.step.set('closed');
  }

  protected request(): void {
    const { email, password } = this.addressForm.getRawValue();
    const errors: Partial<Record<FieldName, string>> = {};
    if (!/^\S+@\S+\.\S+$/.test(email.trim())) {
      errors.email = this.translate.instant('register.errors.email');
    }
    if (!password) {
      errors.password = this.translate.instant('password.errors.current');
    }
    this.clearMessages();
    this.errors.set(errors);
    if (Object.keys(errors).length) {
      return;
    }
    this.busy.set(true);
    this.api.requestEmailChange({ email: email.trim(), currentPassword: password }).subscribe({
      next: () => {
        this.busy.set(false);
        this.target.set(email.trim());
        this.codeForm.reset();
        this.step.set('code');
      },
      error: (error: unknown) => this.refuse(error),
    });
  }

  protected confirm(): void {
    const code = this.codeForm.controls.code.value.replace(/\s/g, '');
    this.clearMessages();
    if (!/^\d{4,10}$/.test(code)) {
      this.errors.set({ code: this.translate.instant('verify.codeMissing') });
      return;
    }
    this.busy.set(true);
    this.api.confirmEmailChange({ code }).subscribe({
      next: (user) => {
        this.busy.set(false);
        this.session.update(user);
        this.addressForm.reset();
        this.step.set('closed');
        this.saved.set(true);
      },
      error: (error: unknown) => this.refuse(error),
    });
  }

  private refuse(error: unknown): void {
    this.busy.set(false);
    const code = problemCode(error);
    const message = errorMessage(this.translate, code);
    if (code === 'CURRENT_PASSWORD_INVALID') {
      this.errors.set({ password: message });
    } else if (code === 'EMAIL_UNCHANGED') {
      this.errors.set({ email: message });
    } else if (code === 'OTP_INVALID' || code === 'OTP_EXPIRED') {
      this.errors.set({ code: message });
    } else {
      this.failure.set(message);
    }
  }

  private clearMessages(): void {
    this.errors.set({});
    this.failure.set(null);
    this.saved.set(false);
  }
}
