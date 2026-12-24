import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { MeSearchAlertsService, SearchAlertItem } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';
import { summaryParts } from './alert-summary';

/** F-CLI-17 : mes alertes de recherche. */
@Component({
  selector: 'pm-my-alerts',
  imports: [Button, DatePipe, RouterLink, TranslatePipe],
  styleUrl: '../reservations/reservations.scss',
  template: `
    <div class="mine pm-container">
      <h1 class="heading-1">{{ 'alerts.title' | translate }}</h1>
      <p>{{ 'alerts.intro' | translate }}</p>
      @if (error(); as message) {
        <p role="alert">{{ message }}</p>
      }
      @if (items(); as list) {
        @if (list.length === 0) {
          <p data-alerts-empty>{{ 'alerts.empty' | translate }}</p>
          <a routerLink="/location-voiture">{{ 'alerts.seeSearch' | translate }}</a>
        }
        <ul class="mine__list">
          @for (item of list; track item.id) {
            <li class="mine__item" data-alert-item>
              <span class="mine__title">
                @if (item.name) {
                  {{ item.name }}
                } @else {
                  @for (part of parts(item); track $index) {
                    {{ $index ? ' · ' : '' }}{{ part.key | translate: part.params }}
                  }
                }
                <small
                  >{{ 'alerts.since' | translate }}
                  {{ item.createdAt | date: 'dd/MM/yyyy' : 'Africa/Dakar' }}</small
                >
              </span>
              <button
                pmButton
                variant="ghost"
                type="button"
                data-alert-delete
                (click)="remove(item)"
              >
                {{ 'alerts.delete' | translate }}
              </button>
            </li>
          }
        </ul>
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MyAlerts {
  private readonly api = inject(MeSearchAlertsService);
  private readonly translate = inject(TranslateService);

  protected readonly items = signal<SearchAlertItem[] | null>(null);
  protected readonly error = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('alerts.metaTitle'));
    this.api.listMySearchAlerts().subscribe({
      next: (list) => this.items.set(list),
      error: (failure: unknown) =>
        this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }

  protected parts(item: SearchAlertItem) {
    return summaryParts(item.criteria);
  }

  protected remove(item: SearchAlertItem): void {
    this.api.deleteSearchAlert(item.id).subscribe({
      next: () => this.items.update((list) => (list ?? []).filter((entry) => entry !== item)),
      error: (failure: unknown) =>
        this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }
}
