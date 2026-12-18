import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerDashboard as Figures, OwnerMovement, OwnerOverviewService } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { FcfaPipe } from '../shared/pipes/fcfa.pipe';
import { OwnerContext } from './owner-context';

/** F-PRO-60. Le chiffre d'affaires n'est affiché que si le serveur l'envoie : un gestionnaire ne le reçoit pas. */
@Component({
  selector: 'pm-owner-dashboard',
  imports: [DatePipe, FcfaPipe, RouterLink, TranslatePipe],
  template: `
    <section class="ov" aria-labelledby="dashboard-title">
      <h1 id="dashboard-title" class="heading-1">{{ 'ownerDashboard.title' | translate }}</h1>
      @if (error(); as message) {
        <p class="ov__error" role="alert">{{ message }}</p>
      }
      @if (data(); as d) {
        <dl class="ov__tiles">
          @if (d.revenue !== undefined) {
            <div class="ov__tile" data-tile="revenue">
              <dt>{{ 'ownerDashboard.revenue' | translate }}</dt>
              <dd>{{ d.revenue | fcfa }}</dd>
              <dd>
                <small>{{ 'ownerDashboard.revenueNote' | translate }}</small>
              </dd>
            </div>
          }
          @if (d.revenueAfterCommission !== undefined) {
            <div class="ov__tile" data-tile="after-commission">
              <dt>{{ 'ownerDashboard.afterCommission' | translate }}</dt>
              <dd>{{ d.revenueAfterCommission | fcfa }}</dd>
              <dd>
                <small>{{ 'ownerDashboard.afterCommissionNote' | translate }}</small>
              </dd>
            </div>
          }
          <div class="ov__tile" data-tile="occupancy">
            <dt>{{ 'ownerDashboard.occupancy' | translate }}</dt>
            <dd>{{ d.occupancyPercent }}&nbsp;%</dd>
            <dd>
              <small>{{ 'ownerDashboard.occupancyNote' | translate }}</small>
            </dd>
          </div>
          <div class="ov__tile" data-tile="available">
            <dt>{{ 'ownerDashboard.available' | translate }}</dt>
            <dd>
              {{
                'ownerDashboard.availableOf'
                  | translate: { count: d.availableVehicles, total: d.vehicles }
              }}
            </dd>
          </div>
        </dl>
        @for (group of groups; track group) {
          <div class="ov__card" [attr.data-movements]="group">
            <h2 class="heading-3">{{ 'ownerDashboard.' + group | translate }}</h2>
            @if (movements(d, group).length === 0) {
              <p class="ov__muted">{{ 'ownerDashboard.none.' + group | translate }}</p>
            } @else {
              <ul class="ov__list">
                @for (item of movements(d, group); track item.id) {
                  <li>
                    <a
                      class="ov__link"
                      routerLink="/espace/reservations"
                      [queryParams]="{ reference: item.reference }"
                    >
                      <strong
                        >{{ item.at | date: 'HH:mm' : 'Africa/Dakar' }} · {{ item.vehicle }}</strong
                      >
                      <span class="ov__muted"
                        >{{ item.clientName }} · {{ item.reference }} ·
                        {{ 'reservations.status.' + item.status | translate }}</span
                      >
                    </a>
                  </li>
                }
              </ul>
            }
          </div>
        }
        <div class="ov__card" data-recent-reviews>
          <h2 class="heading-3">
            {{ 'ownerDashboard.reviews' | translate }}
            @if (d.reviewCount > 0) {
              · {{ d.reviewAverage }}/5 ({{ d.reviewCount }})
            }
          </h2>
          @if (d.recentReviews.length === 0) {
            <p class="ov__muted">{{ 'ownerDashboard.none.reviews' | translate }}</p>
          } @else {
            <ul class="ov__list">
              @for (review of d.recentReviews; track review.id) {
                <li>
                  <a class="ov__link" routerLink="/espace/avis">
                    <strong>{{ review.author }} · {{ review.rating }}/5</strong>
                    @if (review.comment) {
                      <span class="ov__muted">{{ review.comment }}</span>
                    }
                  </a>
                </li>
              }
            </ul>
          }
        </div>
      } @else if (!error()) {
        <p role="status">{{ 'establishments.loading' | translate }}</p>
      }
    </section>
  `,
  styleUrl: './owner-overview.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerDashboard {
  private readonly api = inject(OwnerOverviewService);
  private readonly translate = inject(TranslateService);
  private readonly context = inject(OwnerContext);

  protected readonly groups = ['departures', 'returns'] as const;
  protected readonly data = signal<Figures | null>(null);
  protected readonly error = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('ownerDashboard.metaTitle'));
    effect((onCleanup) => {
      const parkingId = this.context.selectedId();
      // Les chiffres d'un autre établissement ne restent jamais à l'écran.
      this.data.set(null);
      this.error.set(null);
      if (!parkingId) {
        return;
      }
      const call = this.api.getParkingDashboard(parkingId).subscribe({
        next: (found) => this.data.set(found),
        error: (failure: unknown) =>
          this.error.set(errorMessage(this.translate, problemCode(failure))),
      });
      onCleanup(() => call.unsubscribe());
    });
  }

  protected movements(d: Figures, group: 'departures' | 'returns'): OwnerMovement[] {
    return d[group];
  }
}
