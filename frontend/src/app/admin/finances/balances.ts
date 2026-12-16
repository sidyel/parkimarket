import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminBalancesService, AdminOwnerBalance } from '../../api';
import { downloadCsv, toCsv } from '../../shared/csv/csv';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Button } from '../../shared/ui/button/button';

/** F-ADM-32, F-ADM-30 : les soldes de chaque propriétaire qui a quelque chose d'ouvert, et l'export. */
@Component({
  selector: 'pm-admin-balances',
  imports: [Button, DatePipe, FcfaPipe, RouterLink, TranslatePipe],
  template: `
    <div class="bal">
      <div class="bal__head">
        <h1 class="heading-1">{{ 'adminFinances.title' | translate }}</h1>
        <button
          pmButton
          variant="secondary"
          type="button"
          [disabled]="!items()?.length"
          (click)="exportCsv()"
        >
          {{ 'adminFinances.export' | translate }}
        </button>
      </div>
      <p class="bal__note">
        <a routerLink="/admin/remboursements">{{ 'adminFinances.refundLink' | translate }}</a>
      </p>
      @if (items(); as list) {
        @if (list.length === 0) {
          <p>{{ 'adminFinances.empty' | translate }}</p>
        } @else {
          <table class="bal__table">
            <thead>
              <tr>
                <th scope="col">{{ 'adminFinances.owner' | translate }}</th>
                <th scope="col">{{ 'adminFinances.platformOwes' | translate }}</th>
                <th scope="col">{{ 'adminFinances.ownerOwes' | translate }}</th>
                <th scope="col">{{ 'adminFinances.net' | translate }}</th>
                <th scope="col">{{ 'adminFinances.oldest' | translate }}</th>
              </tr>
            </thead>
            <tbody>
              @for (item of list; track item.ownerId) {
                <tr>
                  <th scope="row">
                    <a [routerLink]="['/admin/finances', item.ownerId]">{{ item.ownerName }}</a>
                  </th>
                  <td>{{ item.platformOwes | fcfa }}</td>
                  <td>{{ item.ownerOwes | fcfa }}</td>
                  <td>
                    <strong>{{ item.net | fcfa }}</strong>
                  </td>
                  <td>
                    @if (item.oldestDebt) {
                      {{ item.oldestDebt | date: 'dd/MM/yyyy' : 'Africa/Dakar' }}
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
      } @else {
        <p role="status">{{ 'establishments.loading' | translate }}</p>
      }
    </div>
  `,
  styleUrl: './finances.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminBalances {
  protected readonly items = signal<AdminOwnerBalance[] | null>(null);
  private readonly translate = inject(TranslateService);

  constructor() {
    inject(Title).setTitle(this.translate.instant('adminFinances.metaTitle'));
    inject(AdminBalancesService)
      .listOwnerBalances()
      .subscribe({ next: (list) => this.items.set(list), error: () => this.items.set([]) });
  }

  protected exportCsv(): void {
    const label = (key: string) => this.translate.instant(`adminFinances.csv.${key}`);
    downloadCsv(
      'soldes.csv',
      toCsv(
        ['owner', 'platformOwes', 'ownerOwes', 'blocked', 'net', 'oldest'].map(label),
        (this.items() ?? []).map((item) => [
          item.ownerName,
          item.platformOwes,
          item.ownerOwes,
          item.blocked,
          item.net,
          item.oldestDebt ? new Date(item.oldestDebt).toISOString().slice(0, 10) : '',
        ]),
      ),
    );
  }
}
