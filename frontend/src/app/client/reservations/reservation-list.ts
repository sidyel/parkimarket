import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { MeReservationsService, ReservationSummary } from '../../api';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Badge } from '../../shared/ui/badge/badge';

const TABS = ['upcoming', 'ongoing', 'finished', 'cancelled'] as const;
type Tab = (typeof TABS)[number];

export function tabOf(status: string): Tab {
  switch (status) {
    case 'EN_ATTENTE_PAIEMENT':
    case 'EN_ATTENTE_CONFIRMATION':
    case 'CONFIRMEE':
      return 'upcoming';
    case 'EN_COURS':
    case 'EN_LITIGE':
      return 'ongoing';
    case 'TERMINEE':
      return 'finished';
    default:
      return 'cancelled';
  }
}

/** F-CLI-25 : mes réservations par statut, les plus récentes d'abord. */
@Component({
  selector: 'pm-reservation-list',
  imports: [Badge, DatePipe, FcfaPipe, RouterLink, TranslatePipe],
  template: `
    <div class="mine pm-container">
      <h1 class="heading-1">{{ 'reservations.title' | translate }}</h1>
      @if (items(); as list) {
        @if (list.length === 0) {
          <p>{{ 'reservations.empty' | translate }}</p>
          <a routerLink="/location-voiture">{{ 'reservations.seeCars' | translate }}</a>
        } @else {
          <div class="mine__tabs">
            @for (option of tabs; track option) {
              <button
                type="button"
                class="mine__tab"
                [attr.aria-pressed]="tab() === option"
                (click)="chosen.set(option)"
              >
                {{ 'reservations.tabs.' + option | translate }}
              </button>
            }
          </div>
          @if (shown().length === 0) {
            <p>{{ 'reservations.emptyTab' | translate }}</p>
          }
        }
        <ul class="mine__list">
          @for (item of shown(); track item.id) {
            <li>
              <a class="mine__item" [routerLink]="['/mes-reservations', item.id]">
                <span class="mine__title">{{ item.listingTitle }}</span>
                <span class="mine__meta">
                  {{ item.start | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }} →
                  {{ item.end | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }}
                </span>
                <span class="mine__row">
                  <pm-badge [variant]="tone(item.status)">
                    {{
                      item.noShowDecision === 'ANNULEE'
                        ? 'reservations.noShowCancelled'
                        : ('reservations.status.' + item.status | translate)
                    }}
                  </pm-badge>
                  <strong>{{ item.totalAmount | fcfa }}</strong>
                </span>
              </a>
            </li>
          }
        </ul>
      } @else {
        <div role="status" [attr.aria-label]="'establishments.loading' | translate"></div>
      }
    </div>
  `,
  styleUrl: './reservations.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReservationList {
  protected readonly items = signal<ReservationSummary[] | null>(null);
  protected readonly tabs = TABS;
  protected readonly chosen = signal<Tab | null>(null);
  /** Sans choix : le premier onglet qui contient quelque chose. */
  protected readonly tab = computed<Tab>(() => {
    const present = new Set((this.items() ?? []).map((item) => tabOf(item.status)));
    return this.chosen() ?? TABS.find((tab) => present.has(tab)) ?? 'upcoming';
  });
  protected readonly shown = computed(() =>
    (this.items() ?? []).filter((item) => tabOf(item.status) === this.tab()),
  );

  constructor() {
    inject(Title).setTitle(inject(TranslateService).instant('reservations.metaTitle'));
    inject(MeReservationsService)
      .listMyReservations()
      .subscribe({ next: (list) => this.items.set(list), error: () => this.items.set([]) });
  }

  protected tone(status: string): 'verified' | 'pending' | 'danger' | 'neutral' {
    if (['CONFIRMEE', 'EN_COURS', 'TERMINEE'].includes(status)) {
      return 'verified';
    }
    if (status.startsWith('EN_ATTENTE')) {
      return 'pending';
    }
    return status === 'EN_LITIGE' ? 'danger' : 'neutral';
  }
}
