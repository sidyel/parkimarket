import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { MeReservationsService, ReservationSummary } from '../../api';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Badge } from '../../shared/ui/badge/badge';

/** F-CLI-27 : mes réservations, les plus récentes d'abord. */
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
        }
        <ul class="mine__list">
          @for (item of list; track item.id) {
            <li>
              <a class="mine__item" [routerLink]="['/mes-reservations', item.id]">
                <span class="mine__title">{{ item.listingTitle }}</span>
                <span class="mine__meta">
                  {{ item.start | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }} →
                  {{ item.end | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }}
                </span>
                <span class="mine__row">
                  <pm-badge [variant]="tone(item.status)">
                    {{ 'reservations.status.' + item.status | translate }}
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
