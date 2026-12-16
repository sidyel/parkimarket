import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminDashboardService, AdminIndicators } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { fcfa } from '../../shared/pipes/fcfa.pipe';

/** F-ADM-01 : les chiffres du mois et l'état du moment. */
@Component({
  selector: 'pm-admin-dashboard',
  imports: [FormsModule, TranslatePipe],
  template: `
    <section class="adm" aria-labelledby="dash-title">
      <h1 id="dash-title" class="heading-1">{{ 'adminDashboard.title' | translate }}</h1>
      <label class="adm__field adm__narrow">
        <span>{{ 'adminDashboard.month' | translate }}</span>
        <input
          class="pm-input"
          type="month"
          data-month
          [ngModel]="month()"
          (ngModelChange)="pick($event)"
        />
      </label>
      @if (error(); as message) {
        <p class="adm__error" role="alert">{{ message }}</p>
      }
      @if (data()) {
        @for (group of groups(); track group.title) {
          <h2 class="heading-3">{{ group.title | translate }}</h2>
          <dl class="adm__tiles">
            @for (tile of group.tiles; track tile.id) {
              <div class="adm__tile" [attr.data-indicator]="tile.id">
                <dt>{{ 'adminDashboard.' + tile.id | translate }}</dt>
                <dd>{{ tile.value }}</dd>
              </div>
            }
          </dl>
        }
        <p class="adm__muted">{{ 'adminDashboard.note' | translate }}</p>
      } @else if (!error()) {
        <p role="status">{{ 'establishments.loading' | translate }}</p>
      }
    </section>
  `,
  styleUrl: '../admin-pages.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminDashboard {
  private readonly api = inject(AdminDashboardService);
  private readonly translate = inject(TranslateService);

  protected readonly data = signal<AdminIndicators | null>(null);
  protected readonly month = signal('');
  protected readonly error = signal<string | null>(null);
  private request = 0;

  protected readonly groups = computed(() => {
    const d = this.data();
    if (!d) {
      return [];
    }
    const count = (value: number) => String(value);
    return [
      {
        title: 'adminDashboard.ofTheMonth',
        tiles: [
          { id: 'onlineVolume', value: fcfa(d.onlineVolume) },
          { id: 'cashVolume', value: fcfa(d.cashVolume) },
          { id: 'commissionsEarned', value: fcfa(d.commissionsEarned) },
          { id: 'reservations', value: count(d.reservations) },
          { id: 'newClients', value: count(d.newClients) },
        ],
      },
      {
        title: 'adminDashboard.now',
        tiles: [
          { id: 'cashCommissionsUnsettled', value: fcfa(d.cashCommissionsUnsettled) },
          { id: 'activeParkings', value: count(d.activeParkings) },
          { id: 'publishedListings', value: count(d.publishedListings) },
        ],
      },
    ];
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('adminDashboard.metaTitle'));
    this.load();
  }

  protected pick(month: string): void {
    this.month.set(month);
    this.load();
  }

  private load(): void {
    const mine = ++this.request;
    this.error.set(null);
    this.api.getAdminIndicators(this.month() || undefined).subscribe({
      next: (found) => {
        if (mine === this.request) {
          this.data.set(found);
          this.month.set(found.month);
        }
      },
      error: (failure: unknown) =>
        this.error.set(errorMessage(this.translate, problemCode(failure))),
    });
  }
}
