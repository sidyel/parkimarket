import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CounterCheck, OwnerClientIdentityService, ReservationClient } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Badge } from '../shared/ui/badge/badge';
import { Button } from '../shared/ui/button/button';

/** F-CLI-05, RG-14 : identité du client avant la remise, et « J’ai vu les originaux » au guichet. */
@Component({
  selector: 'pm-counter-identity',
  imports: [Badge, Button, DatePipe, FormsModule, TranslatePipe],
  template: `
    @if (error(); as message) {
      <p class="counter__error" role="alert">{{ message }}</p>
    }
    @if (client(); as c) {
      <div class="counter__who">
        @if (c.photo; as photo) {
          <img [src]="photo.src" alt="" />
        }
        <div>
          <strong>{{ c.identity.firstName }} {{ c.identity.lastName }}</strong>
          @if (c.identity.birthDate) {
            <p>
              {{
                'identity.counter.born'
                  | translate: { date: (c.identity.birthDate | date: 'dd/MM/yyyy') }
              }}
            </p>
          }
          @if (c.identity.licenseDate) {
            <p>
              {{
                'identity.counter.licenseSince'
                  | translate: { date: (c.identity.licenseDate | date: 'dd/MM/yyyy') }
              }}
            </p>
          }
        </div>
      </div>
      @if (c.verifiedHere) {
        <p>
          <pm-badge variant="verified">{{ 'identity.counter.verified' | translate }}</pm-badge>
        </p>
        <p>{{ 'identity.counter.canHandOver' | translate }}</p>
      } @else {
        <p>{{ 'identity.counter.instructions' | translate }}</p>
        <label class="counter__field">
          <span>{{ 'identity.identity.type' | translate }}</span>
          <select class="pm-input" [ngModel]="type()" (ngModelChange)="type.set($event)">
            <option value="CNI">{{ 'identity.type.CNI' | translate }}</option>
            <option value="PASSEPORT">{{ 'identity.type.PASSEPORT' | translate }}</option>
          </select>
        </label>
        <label class="counter__field">
          <span>{{ 'identity.license.expiresOn' | translate }}</span>
          <input
            class="pm-input"
            type="date"
            data-counter-expiry
            [ngModel]="expiresOn()"
            (ngModelChange)="expiresOn.set($event)"
          />
        </label>
        <div>
          <button
            pmButton
            variant="primary"
            type="button"
            [disabled]="busy() || !expiresOn()"
            (click)="confirm()"
          >
            {{ 'identity.counter.confirm' | translate }}
          </button>
        </div>
      }
    }
  `,
  styles: `
    :host {
      display: grid;
      gap: var(--space-3);
      padding: var(--space-4);
      border-radius: var(--radius-md);
      background: var(--surface-sand);
    }
    p {
      margin: 0;
    }
    .counter__who {
      display: flex;
      gap: var(--space-3);
      align-items: center;
    }
    .counter__who img {
      width: 72px;
      height: 72px;
      object-fit: cover;
      border-radius: var(--radius-md);
    }
    .counter__field {
      display: grid;
      gap: var(--space-1);
    }
    .counter__error {
      color: var(--danger);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CounterIdentity {
  private readonly api = inject(OwnerClientIdentityService);
  private readonly translate = inject(TranslateService);

  readonly reservationId = input.required<string>();

  protected readonly client = signal<ReservationClient | null>(null);
  protected readonly type = signal<'CNI' | 'PASSEPORT'>('CNI');
  protected readonly expiresOn = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    effect(() => {
      this.api.getReservationClient(this.reservationId()).subscribe({
        next: (client) => this.client.set(client),
        error: (failure: unknown) => this.fail(failure),
      });
    });
  }

  protected confirm(): void {
    this.error.set(null);
    this.busy.set(true);
    this.api
      .verifyClientAtCounter(this.reservationId(), {
        identityType: this.type() as CounterCheck['identityType'],
        licenseExpiresOn: this.expiresOn(),
      })
      .subscribe({
        next: (client) => {
          this.busy.set(false);
          this.client.set(client);
        },
        error: (failure: unknown) => this.fail(failure),
      });
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    const code = problemCode(failure);
    const own = `identity.errors.${code}`;
    const translated = this.translate.instant(own);
    this.error.set(translated !== own ? translated : errorMessage(this.translate, code));
  }
}
