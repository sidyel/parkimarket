import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { RegistrationChannelEnum, RegistrationService } from '../../../api';
import { errorMessage } from '../../../core/errors/error-message';
import { problemCode } from '../../../core/errors/problem';
import { Tracking } from '../../../core/tracking/tracking';
import { Button } from '../../../shared/ui/button/button';
import { Field } from '../../../shared/ui/field/field';
import { FieldControl } from '../../../shared/ui/field/field-control';
import { PendingRegistrationStore } from '../pending-registration.store';

/** F-CLI-01 : saisie du code reçu par SMS ou e-mail (SEC-05). */
@Component({
  selector: 'pm-verify',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './verify.html',
  styleUrl: '../auth.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Verify {
  private readonly api = inject(RegistrationService);
  private readonly store = inject(PendingRegistrationStore);
  private readonly tracking = inject(Tracking);
  private readonly translate = inject(TranslateService);

  protected readonly pending = this.store.pending;
  protected readonly sms = RegistrationChannelEnum.Sms;
  protected readonly form = new FormGroup({
    code: new FormControl('', { nonNullable: true }),
  });
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly done = signal(false);

  constructor() {
    inject(Title).setTitle(this.translate.instant('verify.metaTitle'));
  }

  protected submit(): void {
    const registration = this.pending();
    const code = this.form.controls.code.value.replace(/\s/g, '');
    this.notice.set(null);
    if (!registration || !/^\d{4,10}$/.test(code)) {
      this.error.set(this.translate.instant('verify.codeMissing'));
      return;
    }
    this.start();
    this.api.verifyOtp({ registrationId: registration.registrationId, code }).subscribe({
      next: () => {
        this.busy.set(false);
        this.done.set(true);
        // MKT-02, MKT-11 : inscription terminée (`sign_up`, `CompleteRegistration`).
        this.tracking.event('sign_up');
        this.store.clear();
      },
      error: (error: unknown) => this.refuse(error),
    });
  }

  protected resend(): void {
    const registration = this.pending();
    if (!registration) {
      return;
    }
    this.notice.set(null);
    this.start();
    this.api.resendOtp({ registrationId: registration.registrationId }).subscribe({
      next: (renewed) => {
        this.busy.set(false);
        this.store.set(renewed);
        this.form.reset();
        this.notice.set(this.translate.instant('verify.resent'));
      },
      error: (error: unknown) => this.refuse(error),
    });
  }

  private start(): void {
    this.error.set(null);
    this.busy.set(true);
  }

  private refuse(error: unknown): void {
    this.busy.set(false);
    this.error.set(errorMessage(this.translate, problemCode(error)));
  }
}
