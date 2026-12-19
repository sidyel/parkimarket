import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerListingsService, Terms } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';
import { Field } from '../shared/ui/field/field';
import { FieldControl } from '../shared/ui/field/field-control';

const text = () => new FormControl('', { nonNullable: true });

/** Conditions de location (F-CLI-14, RG-14), préremplies avec les valeurs par défaut. */
@Component({
  selector: 'pm-rental-policy',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, TranslatePipe],
  templateUrl: './rental-policy.html',
  styleUrl: '../client/establishments/establishments.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RentalPolicy {
  private readonly api = inject(OwnerListingsService);
  private readonly translate = inject(TranslateService);

  readonly parkingId = input.required<string>();

  protected readonly notice = signal<string | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly form = new FormGroup({
    deposit: text(),
    minDriverAge: text(),
    minLicenseYears: text(),
    kmIncludedPerDay: text(),
    extraKmPrice: text(),
    fuelPricePerEighth: text(),
  });

  constructor() {
    effect(() => {
      const id = this.parkingId();
      untracked(() => {
        this.notice.set(null);
        this.failure.set(null);
        this.api.getRentalPolicy(id).subscribe({
          next: (terms) => this.fill(terms),
          error: (error: unknown) => this.fail(error),
        });
      });
    });
  }

  protected save(): void {
    const value = this.form.getRawValue();
    const number = (entry: unknown) =>
      entry === null || String(entry).trim() === '' ? undefined : Number(entry);
    this.notice.set(null);
    this.failure.set(null);
    this.api
      .saveRentalPolicy(this.parkingId(), {
        deposit: number(value.deposit),
        minDriverAge: number(value.minDriverAge),
        minLicenseYears: number(value.minLicenseYears),
        kmIncludedPerDay: number(value.kmIncludedPerDay),
        extraKmPrice: number(value.extraKmPrice),
        fuelPricePerEighth: number(value.fuelPricePerEighth),
      })
      .subscribe({
        next: (terms) => {
          this.fill(terms);
          this.notice.set(this.translate.instant('policy.saved'));
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  private fill(terms: Terms): void {
    const string = (value: number | undefined) => (value === undefined ? '' : String(value));
    this.form.setValue({
      deposit: string(terms.deposit),
      minDriverAge: string(terms.minDriverAge),
      minLicenseYears: string(terms.minLicenseYears),
      kmIncludedPerDay: string(terms.kmIncludedPerDay),
      extraKmPrice: string(terms.extraKmPrice),
      fuelPricePerEighth: string(terms.fuelPricePerEighth),
    });
  }

  private fail(error: unknown): void {
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
