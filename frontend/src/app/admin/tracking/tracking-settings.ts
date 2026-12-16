import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminSettingsService, Setting } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';

const KEYS = [
  'tracking.google',
  'tracking.gtm_id',
  'tracking.ga4_id',
  'tracking.meta',
  'tracking.meta_pixel_id',
];

/**
 * MKT-01, MKT-10, 15.6 : drapeaux et identifiants de mesure, saisis par l'administrateur (jamais dans le code).
 * Les balises ne se chargent qu'avec le drapeau actif et l'accord du visiteur. Le jeton de l'API Conversions n'est
 * pas ici : il vient de l'environnement (`META_CAPI_TOKEN`).
 */
@Component({
  selector: 'pm-admin-tracking-settings',
  imports: [Button, FormsModule, TranslatePipe],
  template: `
    <div class="trk">
      <h1 class="heading-1">{{ 'adminTracking.title' | translate }}</h1>
      <p class="trk__muted">{{ 'adminTracking.intro' | translate }}</p>
      <form class="trk__form" (ngSubmit)="save()">
        <fieldset class="trk__group">
          <legend>{{ 'adminTracking.google' | translate }}</legend>
          <label class="trk__check">
            <input
              type="checkbox"
              name="google"
              [ngModel]="flag('tracking.google')"
              (ngModelChange)="set('tracking.google', $event ? 'true' : 'false')"
            />
            <span>{{ 'adminTracking.enable' | translate }}</span>
          </label>
          <div class="pm-field">
            <label class="pm-field__label" for="trk-gtm">{{
              'adminTracking.gtm' | translate
            }}</label>
            <input
              id="trk-gtm"
              class="pm-input"
              name="gtm"
              placeholder="GTM-XXXXXXX"
              [ngModel]="text('tracking.gtm_id')"
              (ngModelChange)="set('tracking.gtm_id', $event)"
            />
          </div>
          <div class="pm-field">
            <label class="pm-field__label" for="trk-ga4">{{
              'adminTracking.ga4' | translate
            }}</label>
            <input
              id="trk-ga4"
              class="pm-input"
              name="ga4"
              placeholder="G-XXXXXXXXXX"
              [ngModel]="text('tracking.ga4_id')"
              (ngModelChange)="set('tracking.ga4_id', $event)"
            />
          </div>
        </fieldset>
        <fieldset class="trk__group">
          <legend>{{ 'adminTracking.meta' | translate }}</legend>
          <label class="trk__check">
            <input
              type="checkbox"
              name="meta"
              [ngModel]="flag('tracking.meta')"
              (ngModelChange)="set('tracking.meta', $event ? 'true' : 'false')"
            />
            <span>{{ 'adminTracking.enable' | translate }}</span>
          </label>
          <div class="pm-field">
            <label class="pm-field__label" for="trk-pixel">{{
              'adminTracking.pixel' | translate
            }}</label>
            <input
              id="trk-pixel"
              class="pm-input"
              name="pixel"
              [ngModel]="text('tracking.meta_pixel_id')"
              (ngModelChange)="set('tracking.meta_pixel_id', $event)"
            />
          </div>
        </fieldset>
        <button pmButton variant="accent" type="submit" [disabled]="busy()">
          {{ 'adminTracking.save' | translate }}
        </button>
        @if (saved()) {
          <p role="status">{{ 'adminTracking.saved' | translate }}</p>
        }
        @if (error(); as message) {
          <p class="trk__error" role="alert">{{ message }}</p>
        }
      </form>
    </div>
  `,
  styles: `
    .trk {
      display: grid;
      gap: var(--space-4);
      max-width: 560px;
    }

    .trk__muted {
      margin: 0;
      color: var(--ink-muted);
    }

    .trk__form,
    .trk__group {
      display: grid;
      gap: var(--space-3);
    }

    .trk__group {
      margin: 0;
      padding: var(--space-4);
      border: 1px solid var(--line);
      border-radius: var(--radius-lg);
    }

    .trk__check {
      display: flex;
      align-items: center;
      gap: var(--space-3);
      min-height: 44px;
    }

    .trk__error {
      margin: 0;
      color: var(--danger);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminTrackingSettings {
  private readonly api = inject(AdminSettingsService);
  private readonly translate = inject(TranslateService);

  protected readonly values = signal<Record<string, string>>({});
  protected readonly busy = signal(false);
  protected readonly saved = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('adminTracking.metaTitle'));
    this.api.listSettings().subscribe({ next: (list) => this.fill(list) });
  }

  private fill(list: Setting[]): void {
    this.values.set(
      Object.fromEntries(
        list.filter((item) => KEYS.includes(item.key)).map((item) => [item.key, item.value]),
      ),
    );
  }

  protected flag(key: string): boolean {
    return this.values()[key] === 'true';
  }

  protected text(key: string): string {
    return this.values()[key] ?? '';
  }

  protected set(key: string, value: string): void {
    this.saved.set(false);
    this.values.update((current) => ({ ...current, [key]: value }));
  }

  protected save(): void {
    this.busy.set(true);
    this.error.set(null);
    this.api.updateSettings(this.values()).subscribe({
      next: (list) => {
        this.fill(list);
        this.busy.set(false);
        this.saved.set(true);
      },
      error: (failure) => {
        this.busy.set(false);
        this.error.set(errorMessage(this.translate, problemCode(failure)));
      },
    });
  }
}
