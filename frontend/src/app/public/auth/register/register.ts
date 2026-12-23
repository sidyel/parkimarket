import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  inject,
  signal,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CountryCode, parsePhoneNumberFromString } from 'libphonenumber-js';
import { RegistrationOptions, RegistrationService } from '../../../api';
import { errorMessage } from '../../../core/errors/error-message';
import { problemCode } from '../../../core/errors/problem';
import { DEFAULT_COUNTRY, phoneCountries } from '../../../core/phone/countries';
import { Button } from '../../../shared/ui/button/button';
import { Field } from '../../../shared/ui/field/field';
import { FieldControl } from '../../../shared/ui/field/field-control';
import { PendingRegistrationStore } from '../pending-registration.store';

type FieldName = 'firstName' | 'lastName' | 'phone' | 'email' | 'password';
type FieldErrors = Partial<Record<FieldName, string>>;

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** Champ concerné par chaque refus de l'API. */
const ERROR_FIELDS: Readonly<Record<string, FieldName>> = {
  INVALID_PHONE: 'phone',
  EMAIL_REQUIRED: 'email',
  WEAK_PASSWORD: 'password',
};

/** F-CLI-01 : inscription. Le serveur reste seul juge des règles (SEC-01, SEC-03). */
@Component({
  selector: 'pm-register',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './register.html',
  styleUrl: '../auth.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Register {
  private readonly api = inject(RegistrationService);
  private readonly store = inject(PendingRegistrationStore);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly host: ElementRef<HTMLElement> = inject(ElementRef);

  protected readonly countries = phoneCountries();
  protected readonly form = inject(NonNullableFormBuilder).group({
    firstName: [''],
    lastName: [''],
    country: [DEFAULT_COUNTRY as string],
    phone: [''],
    email: [''],
    password: [''],
  });

  private readonly options = signal<RegistrationOptions | null>(null);
  private readonly country = toSignal(this.form.controls.country.valueChanges, {
    initialValue: this.form.controls.country.value,
  });

  protected readonly dial = computed(
    () => this.countries.find((country) => country.code === this.country())?.dial ?? '',
  );
  /** Hors des pays couverts par SMS, le code part par e-mail : l'adresse devient obligatoire. */
  protected readonly emailRequired = computed(() => {
    const options = this.options();
    return !!options && !options.smsCountries.includes(this.country());
  });
  protected readonly termsPublished = computed(() => this.options()?.termsPublished === true);
  protected readonly passwordLength = computed(() => this.options()?.passwordMinLength);

  protected readonly errors = signal<FieldErrors>({});
  protected readonly failure = signal<string | null>(null);
  protected readonly sending = signal(false);

  constructor() {
    inject(Title).setTitle(this.translate.instant('register.metaTitle'));
    // Sans ces options, le formulaire reste utilisable : l'API refusera ce qui ne convient pas.
    this.api.getRegistrationOptions().subscribe({
      next: (options) => this.options.set(options),
      error: () => this.options.set(null),
    });
  }

  protected submit(): void {
    const value = this.form.getRawValue();
    const phone = parsePhoneNumberFromString(value.phone, value.country as CountryCode);
    const errors = this.validate(!!phone?.isValid());
    this.errors.set(errors);
    this.failure.set(null);
    if (Object.keys(errors).length || !phone) {
      this.focusFirstError(errors);
      return;
    }
    this.sending.set(true);
    this.api
      .register({
        firstName: value.firstName.trim(),
        lastName: value.lastName.trim(),
        phone: phone.number,
        email: value.email.trim() || undefined,
        password: value.password,
      })
      .subscribe({
        next: (registration) => {
          this.store.set(registration);
          void this.router.navigateByUrl('/verification');
        },
        error: (error: unknown) => this.refuse(problemCode(error)),
      });
  }

  private validate(phoneIsValid: boolean): FieldErrors {
    const value = this.form.getRawValue();
    const errors: FieldErrors = {};
    const say = (key: string) => this.translate.instant(key) as string;
    if (!value.firstName.trim()) {
      errors.firstName = say('register.errors.firstName');
    }
    if (!value.lastName.trim()) {
      errors.lastName = say('register.errors.lastName');
    }
    if (!phoneIsValid) {
      errors.phone = errorMessage(this.translate, 'INVALID_PHONE');
    }
    const email = value.email.trim();
    if (!email && this.emailRequired()) {
      errors.email = errorMessage(this.translate, 'EMAIL_REQUIRED');
    } else if (email && !EMAIL_PATTERN.test(email)) {
      errors.email = say('register.errors.email');
    }
    const minLength = this.passwordLength() ?? 1;
    if (
      value.password.length < minLength ||
      !/\p{L}/u.test(value.password) ||
      !/\p{Nd}/u.test(value.password)
    ) {
      errors.password = errorMessage(this.translate, 'WEAK_PASSWORD');
    }
    return errors;
  }

  private refuse(code: string | null): void {
    this.sending.set(false);
    const message = errorMessage(this.translate, code);
    const field = code ? ERROR_FIELDS[code] : undefined;
    if (field) {
      this.errors.set({ [field]: message });
      this.focusFirstError({ [field]: message });
    } else {
      this.failure.set(message);
    }
  }

  private focusFirstError(errors: FieldErrors): void {
    const order: FieldName[] = ['firstName', 'lastName', 'phone', 'email', 'password'];
    const first = order.find((name) => errors[name]);
    this.host.nativeElement.querySelector<HTMLElement>(`[formcontrolname="${first}"]`)?.focus();
  }
}
