import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AuthSession } from '../../../core/auth/auth-session';
import { CHANGE_PASSWORD_PATH } from '../../../core/auth/guards';
import { errorMessage } from '../../../core/errors/error-message';
import { problemCode } from '../../../core/errors/problem';
import { loginIdentifier } from '../../../core/phone/identifier';
import { Button } from '../../../shared/ui/button/button';
import { Field } from '../../../shared/ui/field/field';
import { FieldControl } from '../../../shared/ui/field/field-control';

/** F-CLI-02 : connexion par téléphone ou adresse e-mail. */
@Component({
  selector: 'pm-login',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './login.html',
  styleUrl: '../auth.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Login {
  private readonly session = inject(AuthSession);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly translate = inject(TranslateService);

  protected readonly form = new FormGroup({
    identifier: new FormControl('', { nonNullable: true }),
    password: new FormControl('', { nonNullable: true }),
  });
  protected readonly errors = signal<{ identifier?: string; password?: string }>({});
  protected readonly failure = signal<string | null>(null);
  protected readonly sending = signal(false);

  constructor() {
    inject(Title).setTitle(this.translate.instant('login.metaTitle'));
  }

  protected submit(): void {
    const { identifier, password } = this.form.getRawValue();
    const errors = {
      ...(identifier.trim() ? {} : { identifier: this.say('login.errors.identifier') }),
      ...(password ? {} : { password: this.say('login.errors.password') }),
    };
    this.errors.set(errors);
    this.failure.set(null);
    if (Object.keys(errors).length) {
      return;
    }
    this.sending.set(true);
    this.session.login(loginIdentifier(identifier), password).subscribe({
      next: ({ user }) => {
        void this.router.navigateByUrl(
          user.mustChangePassword ? CHANGE_PASSWORD_PATH : this.destination(),
        );
      },
      error: (error: unknown) => {
        this.sending.set(false);
        this.failure.set(errorMessage(this.translate, problemCode(error)));
      },
    });
  }

  /** Page demandée avant la connexion ; seules les adresses internes sont suivies. */
  private destination(): string {
    const target = this.route.snapshot.queryParamMap.get('retour');
    return target && /^\/(?![/\\])/.test(target) ? target : '/';
  }

  private say(key: string): string {
    return this.translate.instant(key);
  }
}
