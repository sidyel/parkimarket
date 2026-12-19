import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { PasswordResetService, RegistrationService } from '../../../api';
import { errorMessage } from '../../../core/errors/error-message';
import { problemCode } from '../../../core/errors/problem';
import { loginIdentifier } from '../../../core/phone/identifier';
import { isPasswordAcceptable } from '../../../core/validation/password';
import { Button } from '../../../shared/ui/button/button';
import { Field } from '../../../shared/ui/field/field';
import { FieldControl } from '../../../shared/ui/field/field-control';

type FieldName = 'identifier' | 'code' | 'password' | 'confirmation';

/**
 * F-CLI-03 : demande d'un code, puis nouveau mot de passe. L'écran ne dit jamais si un compte
 * existe.
 */
@Component({
  selector: 'pm-forgot-password',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './forgot-password.html',
  styleUrl: '../auth.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ForgotPassword {
  private readonly api = inject(PasswordResetService);
  private readonly translate = inject(TranslateService);

  protected readonly requestForm = new FormGroup({
    identifier: new FormControl('', { nonNullable: true }),
  });
  protected readonly resetForm = new FormGroup({
    code: new FormControl('', { nonNullable: true }),
    password: new FormControl('', { nonNullable: true }),
    confirmation: new FormControl('', { nonNullable: true }),
  });
  /** Identifiant pour lequel un code a été demandé. */
  protected readonly identifier = signal<string | null>(null);
  protected readonly minLength = signal<number | null>(null);
  protected readonly errors = signal<Partial<Record<FieldName, string>>>({});
  protected readonly failure = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly done = signal(false);

  constructor() {
    inject(Title).setTitle(this.translate.instant('forgot.metaTitle'));
    // Lien d'activation envoyé après une réservation au guichet : le téléphone est déjà rempli.
    const phone = inject(ActivatedRoute).snapshot.queryParamMap.get('telephone');
    if (phone) {
      this.requestForm.controls.identifier.setValue(phone);
    }
    inject(RegistrationService)
      .getRegistrationOptions()
      .subscribe({
        next: (options) => this.minLength.set(options.passwordMinLength),
        error: () => this.minLength.set(null),
      });
  }

  protected requestCode(): void {
    const identifier = this.typedIdentifier();
    if (identifier) {
      this.send(identifier, 'forgot.sent');
    }
  }

  /** Code déjà reçu, par exemple envoyé par l'administrateur : en demander un autre l'annulerait. */
  protected useReceivedCode(): void {
    const identifier = this.typedIdentifier();
    if (identifier) {
      this.clearMessages();
      this.identifier.set(identifier);
    }
  }

  private typedIdentifier(): string | null {
    const input = this.requestForm.controls.identifier.value;
    if (!input.trim()) {
      this.errors.set({ identifier: this.say('login.errors.identifier') });
      return null;
    }
    return loginIdentifier(input);
  }

  protected resend(): void {
    const identifier = this.identifier();
    if (identifier) {
      this.send(identifier, 'forgot.resent');
    }
  }

  protected restart(): void {
    this.identifier.set(null);
    this.resetForm.reset();
    this.clearMessages();
  }

  protected reset(): void {
    const identifier = this.identifier();
    const { password, confirmation } = this.resetForm.getRawValue();
    const code = this.resetForm.controls.code.value.replace(/\s/g, '');
    const errors: Partial<Record<FieldName, string>> = {};
    if (!/^\d{4,10}$/.test(code)) {
      errors.code = this.say('verify.codeMissing');
    }
    if (!isPasswordAcceptable(password, this.minLength())) {
      errors.password = errorMessage(this.translate, 'WEAK_PASSWORD');
    }
    if (password !== confirmation) {
      errors.confirmation = this.say('password.errors.confirmation');
    }
    this.clearMessages();
    this.errors.set(errors);
    if (!identifier || Object.keys(errors).length) {
      return;
    }
    this.busy.set(true);
    this.api.resetPassword({ identifier, code, newPassword: password }).subscribe({
      next: () => {
        this.busy.set(false);
        this.done.set(true);
        this.resetForm.reset();
      },
      error: (error: unknown) => this.refuse(error),
    });
  }

  private send(identifier: string, notice: string): void {
    this.clearMessages();
    this.busy.set(true);
    this.api.forgotPassword({ identifier }).subscribe({
      next: () => {
        this.busy.set(false);
        this.identifier.set(identifier);
        this.notice.set(this.say(notice));
      },
      error: (error: unknown) => this.refuse(error),
    });
  }

  private refuse(error: unknown): void {
    this.busy.set(false);
    const code = problemCode(error);
    const message = errorMessage(this.translate, code);
    if (code === 'WEAK_PASSWORD') {
      this.errors.set({ password: message });
    } else if (code === 'OTP_INVALID' || code === 'OTP_EXPIRED') {
      this.errors.set({ code: message });
    } else {
      this.failure.set(message);
    }
  }

  private clearMessages(): void {
    this.errors.set({});
    this.failure.set(null);
    this.notice.set(null);
  }

  private say(key: string): string {
    return this.translate.instant(key);
  }
}
