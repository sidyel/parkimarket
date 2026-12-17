import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { MaintenancePeriod, OwnerMaintenanceService } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { Button } from '../shared/ui/button/button';

/** Réservation qui empêche la maintenance, telle que l'API la décrit dans son refus. */
interface Conflict {
  id: string;
  reference: string;
  start: string;
  end: string;
  clientName?: string;
}

/** F-PRO-15 : les périodes d'indisponibilité d'un véhicule. Un conflit montre les réservations concernées. */
@Component({
  selector: 'pm-vehicle-maintenance',
  imports: [Button, DatePipe, FormsModule, RouterLink, TranslatePipe],
  template: `
    <section class="ov" aria-labelledby="maintenance-title">
      <a [routerLink]="['/espace/vehicules', id]">{{ 'ownerMaintenance.back' | translate }}</a>
      <h1 id="maintenance-title" class="heading-1">{{ 'ownerMaintenance.title' | translate }}</h1>
      <p class="ov__muted">{{ 'ownerMaintenance.intro' | translate }}</p>

      <form class="ov__card ov__form" (ngSubmit)="add()">
        <label class="ov__field">
          <span>{{ 'ownerMaintenance.start' | translate }}</span>
          <input class="pm-input" type="datetime-local" name="start" required [(ngModel)]="start" />
        </label>
        <label class="ov__field">
          <span>{{ 'ownerMaintenance.end' | translate }}</span>
          <input class="pm-input" type="datetime-local" name="end" required [(ngModel)]="end" />
        </label>
        <label class="ov__field">
          <span>{{ 'ownerMaintenance.reason' | translate }}</span>
          <input class="pm-input" name="reason" maxlength="200" [(ngModel)]="reason" />
        </label>
        <div class="ov__row">
          <button pmButton variant="primary" type="submit" [disabled]="busy() || !start || !end">
            {{ 'ownerMaintenance.add' | translate }}
          </button>
        </div>
      </form>

      @if (conflicts().length > 0) {
        <div class="ov__card" role="alert" data-conflicts>
          <h2 class="heading-3">{{ 'ownerMaintenance.conflictTitle' | translate }}</h2>
          <p class="ov__muted">{{ 'ownerMaintenance.conflictHint' | translate }}</p>
          <ul class="ov__list">
            @for (conflict of conflicts(); track conflict.id) {
              <li>
                <a
                  class="ov__link"
                  routerLink="/espace/reservations"
                  [queryParams]="{ reference: conflict.reference }"
                >
                  <strong>{{ conflict.reference }} · {{ conflict.clientName }}</strong>
                  <span class="ov__muted"
                    >{{ conflict.start | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }} →
                    {{ conflict.end | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }}</span
                  >
                </a>
              </li>
            }
          </ul>
        </div>
      } @else if (error(); as message) {
        <p class="ov__error" role="alert">{{ message }}</p>
      }

      @if (periods(); as list) {
        @if (list.length === 0) {
          <p>{{ 'ownerMaintenance.empty' | translate }}</p>
        }
        <ul class="ov__list">
          @for (period of list; track period.id) {
            <li class="ov__card" data-period>
              <strong
                >{{ period.start | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }} →
                {{ period.end | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }}</strong
              >
              @if (period.reason) {
                <span class="ov__muted">{{ period.reason }}</span>
              }
              <div class="ov__row">
                @if (removing() === period.id) {
                  <button
                    pmButton
                    variant="secondary"
                    size="sm"
                    type="button"
                    [disabled]="busy()"
                    (click)="remove(period)"
                  >
                    {{ 'ownerMaintenance.confirm' | translate }}
                  </button>
                  <button
                    pmButton
                    variant="ghost"
                    size="sm"
                    type="button"
                    (click)="removing.set(null)"
                  >
                    {{ 'ownerMaintenance.keep' | translate }}
                  </button>
                } @else {
                  <button
                    pmButton
                    variant="ghost"
                    size="sm"
                    type="button"
                    (click)="removing.set(period.id)"
                  >
                    {{ 'ownerMaintenance.remove' | translate }}
                  </button>
                }
              </div>
            </li>
          }
        </ul>
      } @else if (!error()) {
        <p role="status">{{ 'establishments.loading' | translate }}</p>
      }
    </section>
  `,
  styleUrl: './owner-overview.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class VehicleMaintenance {
  private readonly api = inject(OwnerMaintenanceService);
  private readonly translate = inject(TranslateService);

  /** Véhicule, lu dans la route. */
  protected readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id')!;

  protected start = '';
  protected end = '';
  protected reason = '';

  protected readonly periods = signal<MaintenancePeriod[] | null>(null);
  protected readonly conflicts = signal<Conflict[]>([]);
  protected readonly removing = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('ownerMaintenance.metaTitle'));
    this.load();
  }

  private load(): void {
    this.api.listMaintenance(this.id).subscribe({
      next: (list) => this.periods.set(list),
      error: (failure: unknown) => this.fail(failure),
    });
  }

  protected add(): void {
    this.error.set(null);
    this.conflicts.set([]);
    this.busy.set(true);
    this.api
      .createMaintenance(this.id, {
        start: this.start,
        end: this.end,
        reason: this.reason.trim() || undefined,
      })
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.start = this.end = this.reason = '';
          this.load();
        },
        error: (failure: unknown) => this.fail(failure),
      });
  }

  protected remove(period: MaintenancePeriod): void {
    this.error.set(null);
    this.busy.set(true);
    this.api.deleteMaintenance(this.id, period.id).subscribe({
      next: () => {
        this.busy.set(false);
        this.removing.set(null);
        this.load();
      },
      error: (failure: unknown) => this.fail(failure),
    });
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    const found =
      failure instanceof HttpErrorResponse
        ? (failure.error as { reservations?: Conflict[] } | null)?.reservations
        : undefined;
    this.conflicts.set(found ?? []);
    const code = problemCode(failure);
    const own = `ownerMaintenance.errors.${code}`;
    this.error.set(
      this.translate.instant(own) !== own
        ? this.translate.instant(own)
        : errorMessage(this.translate, code),
    );
  }
}
