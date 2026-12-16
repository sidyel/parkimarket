import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminSettingsService, Setting } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';

interface Field {
  /** Sert de clé de traduction et de repère ; la clé en base contient des points. */
  id: string;
  key: string;
  options?: readonly string[];
}

const policy = (name: string): Field[] => [
  { id: `${name}Window`, key: `cancellation.${name}.window_hours` },
  { id: `${name}Before`, key: `cancellation.${name}.before_percent` },
  { id: `${name}After`, key: `cancellation.${name}.after_percent` },
];

/** Les paramètres de F-ADM-50, groupés comme le cahier les cite. */
const GROUPS: readonly { id: string; fields: readonly Field[] }[] = [
  {
    id: 'reservations',
    fields: [{ id: 'confirmationHours', key: 'rental.confirmation_hours' }],
  },
  {
    id: 'sales',
    fields: [
      { id: 'holdHours', key: 'sale.hold_hours' },
      { id: 'maxHoldHours', key: 'sale.max_hold_hours' },
    ],
  },
  {
    id: 'debt',
    fields: [
      { id: 'debtReminderDays', key: 'finance.cash_debt_reminder_days' },
      { id: 'debtMaxAmount', key: 'finance.cash_debt_max_amount' },
      { id: 'debtMaxDays', key: 'finance.cash_debt_max_days' },
    ],
  },
  {
    id: 'cancellation',
    fields: [
      {
        id: 'defaultPolicy',
        key: 'rental.default_cancellation_policy',
        options: ['SOUPLE', 'MODEREE', 'STRICTE'],
      },
      ...policy('souple'),
      ...policy('moderee'),
      ...policy('stricte'),
    ],
  },
  {
    id: 'support',
    fields: [
      { id: 'supportPhone', key: 'support.phone' },
      { id: 'supportEmail', key: 'support.email' },
    ],
  },
];

/** F-ADM-50 : paramètres généraux. Seules les valeurs modifiées sont envoyées, en une fois. */
@Component({
  selector: 'pm-admin-settings',
  imports: [Button, FormsModule, RouterLink, TranslatePipe],
  template: `
    <section class="adm adm__narrow" aria-labelledby="settings-title">
      <h1 id="settings-title" class="heading-1">{{ 'adminSettings.title' | translate }}</h1>
      <p class="adm__muted">
        {{ 'adminSettings.serviceFee' | translate }}
        <a routerLink="/admin/commissions">{{ 'adminSettings.serviceFeeLink' | translate }}</a>
      </p>
      @if (error(); as message) {
        <p class="adm__error" role="alert">{{ message }}</p>
      }
      @if (saved()) {
        <p class="adm__ok" role="status">{{ 'adminSettings.saved' | translate }}</p>
      }
      @if (loaded()) {
        <form class="adm" (ngSubmit)="save()">
          @for (group of groups; track group.id) {
            <fieldset class="adm__card">
              <legend class="heading-3">{{ 'adminSettings.group.' + group.id | translate }}</legend>
              <p class="adm__muted">{{ 'adminSettings.hint.' + group.id | translate }}</p>
              @for (field of group.fields; track field.key) {
                @if (field.options) {
                  <label class="adm__field">
                    <span>{{ 'adminSettings.field.' + field.id | translate }}</span>
                    <select
                      class="pm-input"
                      [name]="field.id"
                      [ngModel]="values()[field.key]"
                      (ngModelChange)="edit(field.key, $event)"
                    >
                      @for (option of field.options; track option) {
                        <option [value]="option">
                          {{ 'adminSettings.policy.' + option | translate }}
                        </option>
                      }
                    </select>
                  </label>
                } @else {
                  <label class="adm__field">
                    <span>{{ 'adminSettings.field.' + field.id | translate }}</span>
                    <input
                      class="pm-input"
                      [name]="field.id"
                      [attr.data-setting]="field.key"
                      [ngModel]="values()[field.key]"
                      (ngModelChange)="edit(field.key, $event)"
                    />
                  </label>
                }
              }
            </fieldset>
          }
          <div class="adm__actions">
            <button pmButton variant="primary" type="submit" [disabled]="busy() || !dirty()">
              {{ 'adminSettings.save' | translate }}
            </button>
          </div>
        </form>
      } @else if (!error()) {
        <p role="status">{{ 'establishments.loading' | translate }}</p>
      }
    </section>
  `,
  styleUrl: '../admin-pages.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminSettings {
  private readonly api = inject(AdminSettingsService);
  private readonly translate = inject(TranslateService);

  protected readonly groups = GROUPS;
  protected readonly loaded = signal(false);
  protected readonly values = signal<Record<string, string>>({});
  private readonly stored = signal<Record<string, string>>({});
  protected readonly busy = signal(false);
  protected readonly saved = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly changes = computed(() =>
    Object.fromEntries(
      Object.entries(this.values()).filter(([key, value]) => value !== this.stored()[key]),
    ),
  );
  protected readonly dirty = computed(() => Object.keys(this.changes()).length > 0);

  constructor() {
    inject(Title).setTitle(this.translate.instant('adminSettings.metaTitle'));
    this.api.listSettings().subscribe({
      next: (list) => this.accept(list),
      error: (failure: unknown) => this.fail(failure),
    });
  }

  protected edit(key: string, value: string): void {
    this.saved.set(false);
    this.values.update((current) => ({ ...current, [key]: value }));
  }

  protected save(): void {
    this.error.set(null);
    this.saved.set(false);
    this.busy.set(true);
    this.api.updateSettings(this.changes()).subscribe({
      next: (list) => {
        this.busy.set(false);
        this.accept(list);
        this.saved.set(true);
      },
      error: (failure: unknown) => this.fail(failure),
    });
  }

  private accept(list: Setting[]): void {
    const shown = new Set(GROUPS.flatMap((group) => group.fields.map((field) => field.key)));
    const values = Object.fromEntries(
      list.filter((setting) => shown.has(setting.key)).map((s) => [s.key, s.value]),
    );
    this.stored.set(values);
    this.values.set({ ...values });
    this.loaded.set(true);
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    this.error.set(errorMessage(this.translate, problemCode(failure)));
  }
}
