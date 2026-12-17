import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerOverviewService, Planning, PlanningEvent, PlanningVehicle } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';
import { addDays, mondayOf, touches } from './planning-days';

type Scale = 'week' | 'day';

/**
 * F-PRO-30 : planning de tout le parc, pensé pour un téléphone. La semaine montre sept cases par véhicule ;
 * toucher un jour ouvre ce jour, avec les heures, le client et le lien vers chaque réservation.
 */
@Component({
  selector: 'pm-owner-planning',
  imports: [Button, DatePipe, RouterLink, TranslatePipe],
  template: `
    <div class="ov">
      <div class="ov__row">
        @for (option of scales; track option) {
          <button
            pmButton
            size="sm"
            type="button"
            [variant]="scale() === option ? 'secondary' : 'ghost'"
            [attr.aria-pressed]="scale() === option"
            [attr.data-scale]="option"
            (click)="scale.set(option)"
          >
            {{ 'ownerPlanning.' + option | translate }}
          </button>
        }
      </div>
      <div class="plan__nav">
        <button pmButton variant="ghost" size="sm" type="button" (click)="move(-1)">
          {{ 'ownerPlanning.previous' | translate }}
        </button>
        <input
          class="pm-input plan__date"
          type="date"
          data-planning-date
          [attr.aria-label]="'ownerPlanning.date' | translate"
          [value]="day()"
          (change)="pick($any($event.target).value)"
        />
        <button pmButton variant="ghost" size="sm" type="button" (click)="move(1)">
          {{ 'ownerPlanning.next' | translate }}
        </button>
      </div>
      @if (error(); as message) {
        <p class="ov__error" role="alert">{{ message }}</p>
      }
      @if (data(); as plan) {
        @if (plan.vehicles.length === 0) {
          <p>{{ 'ownerPlanning.noVehicle' | translate }}</p>
        }
        @if (scale() === 'week') {
          <p class="ov__muted">{{ 'ownerPlanning.legend' | translate }}</p>
        }
        <ul class="ov__list">
          @for (vehicle of plan.vehicles; track vehicle.id) {
            <li class="ov__card" [attr.data-planning-vehicle]="vehicle.label">
              <h3 class="plan__vehicle">
                {{ vehicle.label }}
                @if (vehicle.plate) {
                  <span class="ov__muted">{{ vehicle.plate }}</span>
                }
              </h3>
              @if (scale() === 'week') {
                <div class="plan__week">
                  @for (date of week(); track date) {
                    <button
                      type="button"
                      class="plan__cell"
                      [class.plan__cell--booked]="state(vehicle, date) === 'booked'"
                      [class.plan__cell--maintenance]="state(vehicle, date) === 'maintenance'"
                      [attr.data-state]="state(vehicle, date)"
                      [attr.aria-label]="
                        (date | date: 'dd/MM' : 'UTC') +
                        ' : ' +
                        ('ownerPlanning.state.' + state(vehicle, date) | translate)
                      "
                      (click)="open(date)"
                    >
                      <span>{{ 'ownerPlanning.weekday.' + $index | translate }}</span>
                      <strong>{{ date.slice(8) }}</strong>
                      <span aria-hidden="true">{{
                        'ownerPlanning.mark.' + state(vehicle, date) | translate
                      }}</span>
                    </button>
                  }
                </div>
              } @else {
                @let todays = eventsOf(vehicle, day());
                @if (todays.length === 0) {
                  <p class="ov__muted">{{ 'ownerPlanning.state.free' | translate }}</p>
                }
                <ul class="ov__list">
                  @for (event of todays; track $index) {
                    <li>
                      @if (event.reservationId) {
                        <a
                          class="ov__link"
                          routerLink="/espace/reservations"
                          [queryParams]="{ reference: event.reference }"
                        >
                          <strong
                            >{{ event.start | date: 'dd/MM HH:mm' : 'Africa/Dakar' }} →
                            {{ event.end | date: 'dd/MM HH:mm' : 'Africa/Dakar' }}</strong
                          >
                          <span class="ov__muted"
                            >{{ event.clientName }} · {{ event.reference }} ·
                            {{ 'reservations.status.' + event.status | translate }}</span
                          >
                        </a>
                      } @else {
                        <a
                          class="ov__link"
                          [routerLink]="['/espace/vehicules', vehicle.id, 'maintenance']"
                        >
                          <strong
                            >{{ event.start | date: 'dd/MM HH:mm' : 'Africa/Dakar' }} →
                            {{ event.end | date: 'dd/MM HH:mm' : 'Africa/Dakar' }}</strong
                          >
                          <span class="ov__muted"
                            >{{ 'ownerPlanning.state.maintenance' | translate }}
                            @if (event.reason) {
                              · {{ event.reason }}
                            }
                          </span>
                        </a>
                      }
                    </li>
                  }
                </ul>
              }
            </li>
          }
        </ul>
      } @else if (!error()) {
        <p role="status">{{ 'establishments.loading' | translate }}</p>
      }
    </div>
  `,
  styleUrls: ['./owner-overview.scss', './owner-planning.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerPlanning {
  private readonly api = inject(OwnerOverviewService);
  private readonly translate = inject(TranslateService);

  readonly parkingId = input.required<string>();

  protected readonly scales: readonly Scale[] = ['week', 'day'];
  protected readonly scale = signal<Scale>('week');
  protected readonly day = signal(new Date().toISOString().slice(0, 10));
  private readonly monday = computed(() => mondayOf(this.day()));
  protected readonly week = computed(() =>
    Array.from({ length: 7 }, (_, index) => addDays(this.monday(), index)),
  );
  protected readonly data = signal<Planning | null>(null);
  protected readonly error = signal<string | null>(null);

  constructor() {
    // Toujours la semaine entière : passer d'un jour à l'autre ne recharge rien.
    effect((onCleanup) => {
      const call = this.api.getParkingPlanning(this.parkingId(), this.monday(), 7).subscribe({
        next: (found) => {
          this.error.set(null);
          this.data.set(found);
        },
        error: (failure: unknown) =>
          this.error.set(errorMessage(this.translate, problemCode(failure))),
      });
      onCleanup(() => call.unsubscribe());
    });
  }

  protected move(direction: number): void {
    this.day.update((day) => addDays(day, direction * (this.scale() === 'week' ? 7 : 1)));
  }

  protected pick(value: string): void {
    if (value) {
      this.day.set(value);
    }
  }

  protected open(date: string): void {
    this.day.set(date);
    this.scale.set('day');
  }

  protected eventsOf(vehicle: PlanningVehicle, date: string): PlanningEvent[] {
    return (this.data()?.events ?? []).filter(
      (event) => event.vehicleId === vehicle.id && touches(event.start, event.end, date),
    );
  }

  protected state(vehicle: PlanningVehicle, date: string): 'free' | 'booked' | 'maintenance' {
    const events = this.eventsOf(vehicle, date);
    if (events.length === 0) {
      return 'free';
    }
    return events.some((event) => event.reservationId) ? 'booked' : 'maintenance';
  }
}
