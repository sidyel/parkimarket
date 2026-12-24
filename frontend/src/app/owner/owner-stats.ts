import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerStats, OwnerStatsService } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { FcfaPipe } from '../shared/pipes/fcfa.pipe';
import { OwnerContext } from './owner-context';

/**
 * F-PRO-65 : statistiques de l'établissement. Les revenus ne s'affichent que si le serveur les envoie : un
 * gestionnaire ne les reçoit pas. Les vues ne contiennent aucune donnée personnelle.
 */
@Component({
  selector: 'pm-owner-stats',
  imports: [FcfaPipe, FormsModule, TranslatePipe],
  template: `
    <section class="ov" aria-labelledby="stats-title">
      <h1 id="stats-title" class="heading-1">{{ 'ownerStats.title' | translate }}</h1>
      <form class="stats__period" (submit)="$event.preventDefault(); load()">
        <label>
          {{ 'ownerStats.from' | translate }}
          <input type="date" name="from" [(ngModel)]="from" data-stats-from />
        </label>
        <label>
          {{ 'ownerStats.to' | translate }}
          <input type="date" name="to" [(ngModel)]="to" data-stats-to />
        </label>
        <button type="submit" class="stats__apply" data-stats-apply>
          {{ 'ownerStats.apply' | translate }}
        </button>
      </form>
      @if (error(); as message) {
        <p class="ov__error" role="alert">{{ message }}</p>
      }
      @if (data(); as d) {
        <dl class="ov__tiles">
          @if (d.revenue !== undefined) {
            <div class="ov__tile" data-stat="revenue">
              <dt>{{ 'ownerStats.revenue' | translate }}</dt>
              <dd>{{ d.revenue | fcfa }}</dd>
              <dd>
                <small>{{ 'ownerDashboard.revenueNote' | translate }}</small>
              </dd>
            </div>
          }
          <div class="ov__tile" data-stat="rentals">
            <dt>{{ 'ownerStats.rentals' | translate }}</dt>
            <dd>{{ d.rentals }}</dd>
          </div>
          <div class="ov__tile" data-stat="cancellation">
            <dt>{{ 'ownerStats.cancellation' | translate }}</dt>
            <dd>{{ d.cancellationPercent }}&nbsp;%</dd>
            <dd>
              <small>{{
                'ownerStats.cancellationNote' | translate: { count: d.cancellations }
              }}</small>
            </dd>
          </div>
          <div class="ov__tile" data-stat="rating">
            <dt>{{ 'ownerStats.rating' | translate }}</dt>
            <dd>
              @if (d.reviewCount > 0) {
                {{ d.averageRating }}/5 ({{ d.reviewCount }})
              } @else {
                {{ 'ownerStats.noReview' | translate }}
              }
            </dd>
          </div>
          <div class="ov__tile" data-stat="views">
            <dt>{{ 'ownerStats.views' | translate }}</dt>
            <dd>{{ d.totalViews }}</dd>
            <dd>
              <small>{{ 'ownerStats.viewsNote' | translate }}</small>
            </dd>
          </div>
        </dl>

        <div class="ov__card" data-top-vehicles>
          <h2 class="heading-3">{{ 'ownerStats.topVehicles' | translate }}</h2>
          @if (d.vehicles.length === 0) {
            <p class="ov__muted">{{ 'ownerStats.noVehicle' | translate }}</p>
          } @else {
            <div class="stats__scroll">
              <table class="stats__table">
                <thead>
                  <tr>
                    <th scope="col">{{ 'ownerStats.vehicle' | translate }}</th>
                    <th scope="col">{{ 'ownerStats.rentals' | translate }}</th>
                    <th scope="col">{{ 'ownerStats.cancelled' | translate }}</th>
                    @if (d.revenue !== undefined) {
                      <th scope="col">{{ 'ownerStats.revenueShort' | translate }}</th>
                    }
                  </tr>
                </thead>
                <tbody>
                  @for (line of d.vehicles; track line.vehicleId) {
                    <tr>
                      <th scope="row">
                        {{ line.label }}
                        @if (line.plate) {
                          <small class="ov__muted">{{ line.plate }}</small>
                        }
                      </th>
                      <td>{{ line.rentals }}</td>
                      <td>{{ line.cancellations }}</td>
                      @if (d.revenue !== undefined) {
                        <td data-vehicle-revenue>{{ line.revenue ?? 0 | fcfa }}</td>
                      }
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </div>

        <div class="ov__card" data-listing-views>
          <h2 class="heading-3">{{ 'ownerStats.listingViews' | translate }}</h2>
          @if (d.listings.length === 0) {
            <p class="ov__muted">{{ 'ownerStats.noListing' | translate }}</p>
          } @else {
            <ul class="stats__list">
              @for (listing of d.listings; track listing.listingId) {
                <li>
                  <span>{{ listing.title }}</span>
                  <strong>{{ listing.views }}</strong>
                </li>
              }
            </ul>
          }
        </div>

        <div class="ov__card" data-views-per-day>
          <h2 class="heading-3">{{ 'ownerStats.perDay' | translate }}</h2>
          @if (d.viewsPerDay.length === 0) {
            <p class="ov__muted">{{ 'ownerStats.noViews' | translate }}</p>
          } @else {
            <ul class="stats__bars">
              @for (day of d.viewsPerDay; track day.day) {
                <li>
                  <span class="stats__day">{{ day.day }}</span>
                  <span class="stats__bar" [style.width.%]="share(day.views)"></span>
                  <strong>{{ day.views }}</strong>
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
  styleUrls: ['./owner-overview.scss', './owner-stats.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerStatsPage {
  private readonly api = inject(OwnerStatsService);
  private readonly translate = inject(TranslateService);
  private readonly context = inject(OwnerContext);

  protected from = '';
  protected to = '';
  protected readonly data = signal<OwnerStats | null>(null);
  protected readonly error = signal<string | null>(null);
  private readonly peak = computed(() =>
    Math.max(1, ...(this.data()?.viewsPerDay ?? []).map((d) => d.views)),
  );

  constructor() {
    inject(Title).setTitle(this.translate.instant('ownerStats.metaTitle'));
    effect(() => {
      this.context.selectedId();
      // Les chiffres d'un autre établissement ne restent jamais à l'écran ; la période par défaut est le mois.
      this.from = '';
      this.to = '';
      this.load();
    });
  }

  protected share(views: number): number {
    return Math.round((views * 100) / this.peak());
  }

  protected load(): void {
    const parkingId = this.context.selectedId();
    this.data.set(null);
    this.error.set(null);
    if (!parkingId) {
      return;
    }
    this.api.getOwnerStats(parkingId, this.from || undefined, this.to || undefined).subscribe({
      next: (found) => {
        if (parkingId === this.context.selectedId()) {
          this.data.set(found);
          this.from = found.from;
          this.to = found.to;
        }
      },
      error: (failure: unknown) =>
        this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }
}
