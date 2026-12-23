import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AccountService } from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

/**
 * F-CLI-06 : supprimer son compte. On dit d'abord ce qui l'empêche ; sinon le mot de passe confirme. Les données
 * personnelles sont effacées, l'historique financier est conservé sans nom.
 */
@Component({
  selector: 'pm-delete-account-section',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, TranslatePipe],
  templateUrl: './delete-account-section.html',
  styleUrls: ['../../public/auth/auth.scss', './account.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DeleteAccountSection {
  private readonly api = inject(AccountService);
  private readonly session = inject(AuthSession);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);

  protected readonly open = signal(false);
  protected readonly reasons = signal<readonly string[] | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly form = new FormGroup({ password: new FormControl('', { nonNullable: true }) });

  protected start(): void {
    this.open.set(true);
    this.failure.set(null);
    this.api.checkAccountDeletion().subscribe({
      next: (check) => this.reasons.set(check.reasons),
      error: (error: unknown) => this.fail(error),
    });
  }

  protected cancel(): void {
    this.open.set(false);
    this.form.reset();
  }

  protected confirm(): void {
    const password = this.form.controls.password.value;
    if (!password || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.failure.set(null);
    this.api.deleteAccount({ password }).subscribe({
      next: () => this.session.logout().subscribe(() => void this.router.navigateByUrl('/')),
      error: (error: unknown) => {
        this.busy.set(false);
        if (problemCode(error) === 'ACCOUNT_NOT_DELETABLE') {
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
