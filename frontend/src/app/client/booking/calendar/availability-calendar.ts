import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { LucideChevronLeft, LucideChevronRight } from '@lucide/angular';
import { TranslatePipe } from '@ngx-translate/core';
import { BlockedPeriod, PublicAvailabilityService } from '../../../api';

type State = 'free' | 'partial' | 'blocked' | 'past';

interface Day {
  readonly date: string;
  readonly number: number;
  readonly state: State;
  readonly selected: boolean;
}

const DAY_MS = 86_400_000;

/**
 * F-CLI-20 : un mois à la fois, périodes indisponibles grisées d'après `GET /public/listings/{id}/availability`
 * (réservations avec leur marge, maintenance). Un jour entièrement pris ne se choisit pas ; un jour pris en partie
 * reste ouvert, l'heure peut convenir. Dakar est à UTC+0 : les jours se calculent en UTC.
 */
@Component({
  selector: 'pm-availability-calendar',
  imports: [DatePipe, LucideChevronLeft, LucideChevronRight, TranslatePipe],
  template: `
    <div class="cal">
      <div class="cal__head">
        <button
          type="button"
          class="cal__nav"
          [disabled]="!canGoBack()"
          [attr.aria-label]="'booking.calendar.previous' | translate"
          (click)="move(-1)"
        >
          <svg lucideChevronLeft class="pm-ico" [size]="20"></svg>
        </button>
        <span class="cal__month" aria-live="polite">{{ first() | date: 'MMMM y' : 'UTC' }}</span>
        <button
          type="button"
          class="cal__nav"
          [attr.aria-label]="'booking.calendar.next' | translate"
          (click)="move(1)"
        >
          <svg lucideChevronRight class="pm-ico" [size]="20"></svg>
        </button>
      </div>
      <div class="cal__grid">
        @for (name of weekdays; track $index) {
          <span class="cal__weekday" aria-hidden="true">{{
            'booking.calendar.weekdays.' + name | translate
          }}</span>
        }
        @for (blank of blanks(); track blank) {
          <span></span>
        }
        @for (day of days(); track day.date) {
          <button
            type="button"
            class="cal__day"
            [class.cal__day--partial]="day.state === 'partial'"
            [class.cal__day--blocked]="day.state === 'blocked'"
            [class.cal__day--selected]="day.selected"
            [disabled]="day.state === 'blocked' || day.state === 'past'"
            [attr.data-date]="day.date"
            [attr.data-state]="day.state"
            [attr.aria-pressed]="day.selected"
            [attr.aria-label]="
              (day.date | date: 'd MMMM y' : 'UTC') +
              (day.state === 'free' ? '' : ', ' + ('booking.calendar.' + day.state | translate))
            "
            (click)="choose(day.date)"
          >
            {{ day.number }}
          </button>
        }
      </div>
      <p class="cal__legend">
        <span class="cal__key cal__day--blocked"></span>{{ 'booking.calendar.blocked' | translate }}
        <span class="cal__key cal__day--partial"></span>{{ 'booking.calendar.partial' | translate }}
      </p>
    </div>
  `,
  styles: `
    .cal {
      display: grid;
      gap: var(--space-2);
    }

    .cal__head {
      display: flex;
      align-items: center;
      justify-content: space-between;
    }

    .cal__month {
      font-weight: 600;
      text-transform: capitalize;
    }

    .cal__nav,
    .cal__day {
      min-height: 44px;
      border: 1px solid transparent;
      border-radius: var(--radius-md);
      background: transparent;
      color: var(--ink);
      font: inherit;
      cursor: pointer;
    }

    .cal__nav {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      min-width: 44px;
      border-color: var(--line);
    }

    .cal__grid {
      display: grid;
      grid-template-columns: repeat(7, minmax(0, 1fr));
      gap: 2px;
    }

    .cal__weekday {
      text-align: center;
      color: var(--ink-muted);
    }

    .cal__day {
      min-width: 0;
      padding: 0;
      border-color: var(--line);
    }

    .cal__day:disabled,
    .cal__nav:disabled {
      color: var(--ink-muted);
      border-color: transparent;
      cursor: not-allowed;
    }

    .cal__day--partial {
      box-shadow: inset 0 -14px 0 var(--line);
    }

    .cal__day--blocked,
    .cal__day--blocked:disabled {
      background: var(--line);
      text-decoration: line-through;
    }

    .cal__day--selected {
      background: var(--ink);
      color: var(--surface-raised);
    }

    .cal__legend {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: var(--space-2);
      margin: 0;
      color: var(--ink-muted);
    }

    .cal__key {
      width: 20px;
      height: 20px;
      border: 1px solid var(--line-strong);
      border-radius: var(--radius-md);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AvailabilityCalendar {
  readonly listingId = input.required<string>();
  /** Valeurs des champs de l'écran (`AAAA-MM-JJTHH:mm`), vides tant que rien n'est choisi. */
  readonly start = input('');
  readonly end = input('');
  readonly rangeChange = output<{ start: string; end: string }>();

  private readonly api = inject(PublicAvailabilityService);

  protected readonly weekdays = ['1', '2', '3', '4', '5', '6', '7'];
  private readonly today = new Date().toISOString().slice(0, 10);
  private readonly month = signal(this.today.slice(0, 7));
  private readonly blocked = signal<readonly BlockedPeriod[]>([]);

  protected readonly first = computed(() => Date.parse(`${this.month()}-01T00:00:00Z`));
  protected readonly canGoBack = computed(() => this.month() > this.today.slice(0, 7));
  protected readonly blanks = computed(() =>
    Array.from({ length: (new Date(this.first()).getUTCDay() + 6) % 7 }, (_, index) => index),
  );
  protected readonly days = computed<Day[]>(() => {
    const from = this.first();
    const to = this.after(1);
    const startDay = this.start().slice(0, 10);
    const endDay = this.end().slice(0, 10) || startDay;
    const days: Day[] = [];
    for (let at = from; at < to; at += DAY_MS) {
      const date = new Date(at).toISOString().slice(0, 10);
      days.push({
        date,
        number: new Date(at).getUTCDate(),
        state: this.stateOf(date, at),
        selected: startDay !== '' && date >= startDay && date <= endDay,
      });
    }
    return days;
  });

  constructor() {
    effect((onCleanup) => {
      const iso = (at: number) => new Date(at).toISOString().slice(0, 19);
      this.blocked.set([]);
      // En cas d'échec, rien n'est grisé : le serveur refuse de toute façon (RESERVATION_OVERLAP).
      const request = this.api
        .getAvailability(this.listingId(), iso(this.first()), iso(this.after(1)))
        .subscribe({
          next: (found) => this.blocked.set(found.unavailable),
          error: () => this.blocked.set([]),
        });
      onCleanup(() => request.unsubscribe());
    });
  }

  protected move(months: number): void {
    this.month.set(new Date(this.after(months)).toISOString().slice(0, 7));
  }

  /** Premier clic : le début. Second clic plus tard, sans jour pris entre les deux : la fin. */
  protected choose(date: string): void {
    const start = this.start();
    const startDay = start.slice(0, 10);
    const time = start.slice(11, 16) || '08:00';
    if (!start || this.end() || date <= startDay || this.crossesBlockedDay(startDay, date)) {
      this.rangeChange.emit({ start: `${date}T${time}`, end: '' });
    } else {
      this.rangeChange.emit({ start, end: `${date}T${time}` });
    }
  }

  private after(months: number): number {
    const date = new Date(this.first());
    return Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + months, 1);
  }

  private stateOf(date: string, at: number): State {
    if (date < this.today) {
      return 'past';
    }
    let state: State = 'free';
    for (const period of this.blocked()) {
      const start = Date.parse(period.start);
      const end = Date.parse(period.end);
      if (start <= at && end >= at + DAY_MS) {
        return 'blocked';
      }
      if (start < at + DAY_MS && end > at) {
        state = 'partial';
      }
    }
    return state;
  }

  private crossesBlockedDay(from: string, to: string): boolean {
    const low = Date.parse(`${from}T00:00:00Z`);
    const high = Date.parse(`${to}T00:00:00Z`);
    return this.blocked().some((period) => {
      // Premier jour entièrement couvert par la période, s'il y en a un.
      const firstFull = Math.ceil(Date.parse(period.start) / DAY_MS) * DAY_MS;
      return firstFull + DAY_MS <= Date.parse(period.end) && firstFull > low && firstFull < high;
    });
  }
}
