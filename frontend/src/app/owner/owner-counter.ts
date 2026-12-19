import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CounterReservation, Listing, OwnerCounterService, OwnerListingsService } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';
import { OwnerContext } from './owner-context';

/** « 2026-12-19T14:30 » en heure locale, pour un champ date et heure. */
function local(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/**
 * F-PRO-35 : réservation au guichet, en une seule petite étape. Obligatoires : le véhicule loué et le téléphone du
 * client (le compte et le SMS en dépendent). La période est préremplie (maintenant, un jour) ; le nom est facultatif.
 */
@Component({
  selector: 'pm-owner-counter',
  imports: [Button, FormsModule, RouterLink, TranslatePipe],
  template: `
    <section class="ov" aria-labelledby="counter-title">
      <h1 id="counter-title" class="heading-1">{{ 'counter.title' | translate }}</h1>
      <p class="ov__muted">{{ 'counter.intro' | translate }}</p>

      @if (created(); as done) {
        <div class="ov__card" data-counter-done>
          <h2 class="heading-2">{{ 'counter.done' | translate: { reference: done.reference } }}</h2>
          <p>
            {{ (done.newAccount ? 'counter.doneNew' : 'counter.doneKnown') | translate }}
          </p>
          <div class="ov__row">
            <button pmButton variant="primary" type="button" data-handover (click)="handover(done)">
              {{ 'counter.handover' | translate }}
            </button>
            <button pmButton variant="ghost" type="button" (click)="again()">
              {{ 'counter.another' | translate }}
            </button>
          </div>
        </div>
      } @else {
        <form class="ov__card ov__form" (ngSubmit)="send()" data-counter-form>
          <label class="ov__field">
            <span>{{ 'counter.phone' | translate }}</span>
            <input
              class="pm-input"
              type="tel"
              inputmode="tel"
              name="phone"
              autocomplete="off"
              placeholder="+221 77 123 45 67"
              required
              data-phone
              [(ngModel)]="phone"
            />
          </label>
          <label class="ov__field">
            <span>{{ 'counter.listing' | translate }}</span>
            <select class="pm-input" name="listing" required data-listing [(ngModel)]="listingId">
              <option [ngValue]="null" disabled>{{ 'counter.listingChoose' | translate }}</option>
              @for (item of listings(); track item.id) {
                <option [ngValue]="item.id">{{ item.title }}</option>
              }
            </select>
          </label>
          <label class="ov__field">
            <span>{{ 'counter.start' | translate }}</span>
            <input
              class="pm-input"
              type="datetime-local"
              name="start"
              required
              [(ngModel)]="start"
            />
          </label>
          <label class="ov__field">
            <span>{{ 'counter.end' | translate }}</span>
            <input class="pm-input" type="datetime-local" name="end" required [(ngModel)]="end" />
          </label>
          <label class="ov__field">
            <span>{{ 'counter.name' | translate }}</span>
            <input class="pm-input" name="name" maxlength="120" [(ngModel)]="name" />
          </label>
          @if (error(); as message) {
            <p class="ov__error" role="alert">{{ message }}</p>
          }
          <div class="ov__row">
            <button
              pmButton
              variant="primary"
              type="submit"
              data-submit
              [disabled]="!ready() || busy()"
            >
              {{ 'counter.submit' | translate }}
            </button>
            <a routerLink="/espace/reservations">{{ 'checkIn.back' | translate }}</a>
          </div>
        </form>
      }
    </section>
  `,
  styleUrl: './owner-overview.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerCounter {
  private readonly api = inject(OwnerCounterService);
  private readonly listingsApi = inject(OwnerListingsService);
  private readonly context = inject(OwnerContext);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);

  protected readonly listings = signal<Listing[]>([]);
  protected readonly created = signal<CounterReservation | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected phone = '';
  protected name = '';
  protected listingId: string | null = null;
  protected start = local(new Date());
  protected end = local(new Date(Date.now() + 24 * 3600 * 1000));
  private readonly valid = signal(false);
  protected readonly ready = computed(() => this.valid());

  constructor() {
    inject(Title).setTitle(this.translate.instant('counter.metaTitle'));
    effect(() => {
      const parking = this.context.selectedId();
      if (!parking) {
        return;
      }
      untracked(() =>
        this.listingsApi.listListings(parking).subscribe({
          next: (found) => {
            const rentals = found.filter(
              (item) => item.type === 'LOCATION' && item.status === 'PUBLIEE',
            );
            this.listings.set(rentals);
            this.listingId = rentals.length === 1 ? rentals[0].id : null;
            this.check();
          },
          error: () => this.listings.set([]),
        }),
      );
    });
  }

  /** Le bouton s'ouvre quand le téléphone et le véhicule sont donnés (seules choses obligatoires). */
  protected check(): void {
    this.valid.set(this.phone.trim().length >= 8 && !!this.listingId && !!this.start && !!this.end);
  }

  protected send(): void {
    this.check();
    if (!this.ready() || this.busy() || !this.listingId) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.api
      .createCounterReservation({
        listingId: this.listingId,
        start: `${this.start}:00`,
        end: `${this.end}:00`,
        phone: this.phone.trim(),
        clientName: this.name.trim() || undefined,
      })
      .subscribe({
        next: (result) => {
          this.busy.set(false);
          this.created.set(result);
        },
        error: (failure: unknown) => {
          this.busy.set(false);
          this.error.set(errorMessage(this.translate, problemCode(failure)));
        },
      });
  }

  protected handover(done: CounterReservation): void {
    void this.router.navigate(['/espace/reservations', done.id, 'remise']);
  }

  protected again(): void {
    this.created.set(null);
    this.phone = '';
    this.name = '';
  }
}
