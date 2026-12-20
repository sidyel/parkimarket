import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { MeDisputesService, OwnerDisputesService, RentalDispute } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { reduceImage } from '../../shared/files/reduce-image';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';

/**
 * F-CLI-54, F-ADM-40 : le litige d'une location. Le client ou l'établissement l'ouvre (motif et description
 * obligatoires, photos facultatives) ; l'autre partie donne sa version ; la décision de l'administrateur s'affiche
 * ici dès qu'elle est rendue.
 */
@Component({
  selector: 'pm-reservation-disputes',
  imports: [Badge, Button, DatePipe, FcfaPipe, FormsModule, TranslatePipe],
  template: `
    @if (disputes().length || canOpen()) {
      <section class="disp" data-disputes>
        <h2 class="heading-2">{{ 'dispute.title' | translate }}</h2>
        @for (item of disputes(); track item.id) {
          <article class="disp__item" data-dispute>
            <div class="disp__head">
              <strong>{{ item.reason }}</strong>
              <pm-badge [variant]="item.status === 'OUVERT' ? 'pending' : 'verified'">
                {{ 'dispute.status.' + item.status | translate }}
              </pm-badge>
            </div>
            <p class="disp__muted">
              {{ 'dispute.openedBy.' + item.openedBy | translate }} ·
              {{ item.openedAt | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }}
            </p>
            <p>{{ item.description }}</p>
            <ul class="disp__photos">
              @for (photo of item.clientFiles.concat(item.parkingFiles); track $index) {
                <li>
                  <img
                    [src]="photo.src"
                    [attr.srcset]="photo.srcset"
                    sizes="(max-width: 600px) 45vw, 200px"
                    [alt]="'dispute.photoAlt' | translate: { n: $index + 1 }"
                    loading="lazy"
                  />
                </li>
              }
            </ul>
            @if (item.response) {
              <div class="disp__response" data-dispute-response>
                <h3 class="heading-3">{{ 'dispute.otherVersion' | translate }}</h3>
                <p>{{ item.response }}</p>
              </div>
            }
            @if (item.status === 'TRANCHE') {
              <div class="disp__decision" data-dispute-decision>
                <h3 class="heading-3">{{ 'dispute.decision' | translate }}</h3>
                <p>
                  {{ 'dispute.decisions.' + item.decision | translate }}
                  @if (item.decisionAmount) {
                    · {{ item.decisionAmount | fcfa }}
                  }
                </p>
                <p class="disp__muted">{{ item.decisionNote }}</p>
                @if (staff() && item.debtAmount > 0) {
                  <p class="disp__muted" data-dispute-debt>
                    {{ 'dispute.debt' | translate: { amount: (item.debtAmount | fcfa) } }}
                  </p>
                }
                @if (staff() && item.commissionCredit > 0) {
                  <p class="disp__muted" data-dispute-credit>
                    {{ 'dispute.credit' | translate: { amount: (item.commissionCredit | fcfa) } }}
                  </p>
                }
              </div>
            } @else if (!item.response && item.openedBy !== side()) {
              <form class="disp__form" (ngSubmit)="respond()" data-dispute-respond>
                <label class="disp__field">
                  <span>{{ 'dispute.respond' | translate }}</span>
                  <textarea
                    class="pm-input"
                    rows="3"
                    name="answer"
                    maxlength="2000"
                    [(ngModel)]="answer"
                  ></textarea>
                </label>
                <button
                  pmButton
                  variant="secondary"
                  type="submit"
                  [disabled]="busy() || !answer.trim()"
                >
                  {{ 'dispute.send' | translate }}
                </button>
              </form>
            } @else if (item.status === 'OUVERT') {
              <p class="disp__muted">{{ 'dispute.waiting' | translate }}</p>
            }
          </article>
        }
        @if (canOpen() && !hasOpen()) {
          @if (!opening()) {
            <button
              pmButton
              variant="secondary"
              type="button"
              data-open-dispute
              (click)="opening.set(true)"
            >
              {{ 'dispute.open' | translate }}
            </button>
          } @else {
            <form class="disp__form" (ngSubmit)="open()" data-dispute-form>
              <p class="disp__muted">{{ 'dispute.intro' | translate }}</p>
              <label class="disp__field">
                <span>{{ 'dispute.reason' | translate }}</span>
                <input
                  class="pm-input"
                  name="reason"
                  maxlength="120"
                  required
                  [(ngModel)]="reason"
                />
              </label>
              <label class="disp__field">
                <span>{{ 'dispute.description' | translate }}</span>
                <textarea
                  class="pm-input"
                  rows="4"
                  name="description"
                  maxlength="2000"
                  required
                  [(ngModel)]="description"
                ></textarea>
              </label>
              <div class="disp__field">
                <span>{{ 'dispute.photos' | translate }}</span>
                <input
                  class="pm-input"
                  type="file"
                  accept="image/*"
                  multiple
                  data-dispute-photos
                  [attr.aria-label]="'dispute.photos' | translate"
                  (change)="add($event)"
                />
                <span class="disp__muted">{{
                  'checkIn.photoCount' | translate: { n: photos().length }
                }}</span>
              </div>
              <button
                pmButton
                variant="secondary"
                type="submit"
                data-submit-dispute
                [disabled]="busy() || !reason.trim() || !description.trim()"
              >
                {{ 'dispute.submit' | translate }}
              </button>
            </form>
          }
        }
        @if (error(); as message) {
          <p class="disp__error" role="alert">{{ message }}</p>
        }
      </section>
    }
  `,
  styles: `
    .disp {
      display: grid;
      gap: var(--space-3);
      padding: var(--space-4);
      border: 1px solid var(--line);
      border-radius: var(--radius-lg);
      background: var(--surface-raised);
    }

    .disp h2,
    .disp h3,
    .disp p {
      margin: 0;
    }

    .disp__item,
    .disp__form {
      display: grid;
      gap: var(--space-2);
    }

    .disp__head {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: var(--space-2);
    }

    .disp__field {
      display: grid;
      gap: var(--space-1);
    }

    .disp__muted {
      color: var(--ink-muted);
    }

    .disp__error {
      color: var(--danger);
    }

    .disp__photos {
      display: flex;
      flex-wrap: wrap;
      gap: var(--space-2);
      margin: 0;
      padding: 0;
      list-style: none;
    }

    .disp__photos img {
      width: 96px;
      height: 96px;
      border-radius: var(--radius-md);
      object-fit: cover;
    }

    .disp__response,
    .disp__decision {
      display: grid;
      gap: var(--space-1);
      padding: var(--space-3);
      border-radius: var(--radius-md);
      background: var(--surface-sunken);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReservationDisputes {
  readonly reservationId = input.required<string>();
  /** Côté établissement. */
  readonly staff = input(false);
  /** La location est en cours ou rendue : un litige peut s'ouvrir (le délai est contrôlé par le serveur). */
  readonly canOpen = input(false);

  private readonly mine = inject(MeDisputesService);
  private readonly owner = inject(OwnerDisputesService);
  private readonly translate = inject(TranslateService);

  protected readonly disputes = signal<RentalDispute[]>([]);
  protected readonly opening = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly photos = signal<File[]>([]);
  protected reason = '';
  protected description = '';
  protected answer = '';

  constructor() {
    effect(() => {
      const id = this.reservationId();
      const staff = this.staff();
      untracked(() => {
        const list = staff
          ? this.owner.listOwnerReservationDisputes(id)
          : this.mine.listMyReservationDisputes(id);
        list.subscribe({
          next: (found) => this.disputes.set(found),
          error: () => this.disputes.set([]),
        });
      });
    });
  }

  protected side(): 'CLIENT' | 'PARKING' {
    return this.staff() ? 'PARKING' : 'CLIENT';
  }

  protected hasOpen(): boolean {
    return this.disputes().some((item) => item.status === 'OUVERT');
  }

  protected async add(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const chosen = Array.from(input.files ?? []);
    input.value = '';
    const reduced = await Promise.all(chosen.map((file) => reduceImage(file)));
    this.photos.update((current) => [...current, ...reduced]);
  }

  protected open(): void {
    if (this.busy() || !this.reason.trim() || !this.description.trim()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    const id = this.reservationId();
    const reason = this.reason.trim();
    const description = this.description.trim();
    const request = this.staff()
      ? this.owner.openOwnerReservationDispute(id, reason, description, this.photos())
      : this.mine.openMyReservationDispute(id, reason, description, this.photos());
    request.subscribe({
      next: (created) => this.done([...this.disputes(), created]),
      error: (failure: unknown) => this.fail(failure),
    });
  }

  protected respond(): void {
    if (this.busy() || !this.answer.trim()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    const id = this.reservationId();
    const request = this.staff()
      ? this.owner.respondOwnerReservationDispute(id, this.answer.trim())
      : this.mine.respondMyReservationDispute(id, this.answer.trim());
    request.subscribe({
      next: (updated) => this.done(this.disputes().map((d) => (d.id === updated.id ? updated : d))),
      error: (failure: unknown) => this.fail(failure),
    });
  }

  private done(list: RentalDispute[]): void {
    this.busy.set(false);
    this.opening.set(false);
    this.reason = '';
    this.description = '';
    this.answer = '';
    this.photos.set([]);
    this.disputes.set(list);
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    this.error.set(errorMessage(this.translate, problemCode(failure)));
  }
}
