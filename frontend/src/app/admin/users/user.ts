import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { AdminUserDetail, AdminUsersService } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

/** F-ADM-10 : fiche d'un compte, historique, suspension, réactivation, réinitialisation. */
@Component({
  selector: 'pm-admin-user',
  imports: [Button, DatePipe, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './user.html',
  styleUrl: './users.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminUser {
  private readonly api = inject(AdminUsersService);
  private readonly translate = inject(TranslateService);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id')!;

  protected readonly detail = signal<AdminUserDetail | null>(null);
  protected readonly suspending = signal(false);
  protected readonly failure = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly form = new FormGroup({
    reason: new FormControl('', { nonNullable: true }),
  });
  protected readonly reasonError = signal<string | undefined>(undefined);

  constructor() {
    inject(Title).setTitle(this.translate.instant('admin.users.metaTitle'));
    this.load();
  }

  protected askSuspension(): void {
    this.clear();
    this.form.reset();
    this.suspending.set(true);
  }

  protected cancel(): void {
    this.suspending.set(false);
    this.clear();
  }

  protected suspend(): void {
    const reason = this.form.controls.reason.value.trim();
    if (!reason) {
      this.reasonError.set(this.translate.instant('admin.users.reasonMissing'));
      return;
    }
    this.run(this.api.suspendUser(this.id, { reason }), 'admin.users.done.suspended');
  }

  protected reactivate(): void {
    this.run(this.api.reactivateUser(this.id), 'admin.users.done.reactivated');
  }

  protected sendReset(): void {
    this.run(this.api.sendPasswordReset(this.id), 'admin.users.done.reset');
  }

  private run(request: Observable<unknown>, notice: string): void {
    if (this.busy()) {
      return;
    }
    this.clear();
    this.busy.set(true);
    request.subscribe({
      next: () => {
        this.busy.set(false);
        this.suspending.set(false);
        this.notice.set(this.translate.instant(notice));
        this.load();
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private load(): void {
    this.api.getUser(this.id).subscribe({
      next: (detail) => this.detail.set(detail),
      error: (error: unknown) => this.fail(error),
    });
  }

  private clear(): void {
    this.failure.set(null);
    this.notice.set(null);
    this.reasonError.set(undefined);
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
