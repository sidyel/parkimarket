import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { Button } from '../../shared/ui/button/button';
import { Consent } from './consent';

/** 15.6 : au premier accès, mesure d'audience et publicité se choisissent séparément ; refuser tout reste simple. */
@Component({
  selector: 'pm-consent-banner',
  imports: [Button, TranslatePipe],
  template: `
    @if (consent.pending()) {
      <section class="consent" role="dialog" [attr.aria-label]="'consent.title' | translate">
        <h2 class="consent__title">{{ 'consent.title' | translate }}</h2>
        <p>{{ 'consent.text' | translate }}</p>
        <label class="consent__check">
          <input
            type="checkbox"
            [checked]="analytics()"
            (change)="analytics.set(checked($event))"
          />
          <span>{{ 'consent.analytics' | translate }}</span>
        </label>
        <label class="consent__check">
          <input type="checkbox" [checked]="ads()" (change)="ads.set(checked($event))" />
          <span>{{ 'consent.ads' | translate }}</span>
        </label>
        <div class="consent__actions">
          <button pmButton variant="primary" size="sm" type="button" (click)="consent.acceptAll()">
            {{ 'consent.acceptAll' | translate }}
          </button>
          <button pmButton variant="secondary" size="sm" type="button" (click)="save()">
            {{ 'consent.save' | translate }}
          </button>
          <button pmButton variant="ghost" size="sm" type="button" (click)="consent.refuseAll()">
            {{ 'consent.refuseAll' | translate }}
          </button>
        </div>
      </section>
    }
  `,
  styles: `
    .consent {
      position: fixed;
      inset: auto var(--space-4) var(--space-4) var(--space-4);
      z-index: 50;
      display: grid;
      gap: var(--space-2);
      max-width: 560px;
      padding: var(--space-4);
      border: 1px solid var(--line-strong);
      border-radius: var(--radius-lg);
      background: var(--surface-raised);
      box-shadow: var(--shadow-pop);
    }

    .consent__title {
      margin: 0;
      font-family: var(--font-display);
      font-size: 18px;
    }

    .consent p {
      margin: 0;
    }

    .consent__check {
      display: flex;
      align-items: center;
      gap: var(--space-3);
      min-height: 44px;
    }

    .consent__actions {
      display: flex;
      flex-wrap: wrap;
      gap: var(--space-2);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ConsentBanner {
  protected readonly consent = inject(Consent);
  protected readonly analytics = signal(false);
  protected readonly ads = signal(false);

  protected checked(event: Event): boolean {
    return (event.target as HTMLInputElement).checked;
  }

  protected save(): void {
    this.consent.save({ analytics: this.analytics(), ads: this.ads() });
  }
}
