import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerBalance, OwnerBalanceService, OwnerSettlementsService, Settlement } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { downloadCsv, toCsv } from '../shared/csv/csv';
import { FcfaPipe } from '../shared/pipes/fcfa.pipe';
import { Button } from '../shared/ui/button/button';

import { RouterLink } from '@angular/router';
import { OwnerStatement } from './owner-statement';

/**
 * F-PRO-06, F-PRO-62, F-PRO-63 : ce que la plateforme me doit, ce que je lui dois, mes coordonnées de
 * reversement (facultatives : leur absence ne bloque jamais, 8.7) et l'historique des règlements.
 */
@Component({
  selector: 'pm-owner-finances',
  imports: [Button, DatePipe, FcfaPipe, FormsModule, OwnerStatement, RouterLink, TranslatePipe],
  templateUrl: './owner-finances.html',
  styleUrl: './owner-finances.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerFinances {
  private readonly balances = inject(OwnerBalanceService);
  private readonly settlementsApi = inject(OwnerSettlementsService);
  private readonly translate = inject(TranslateService);

  protected readonly balance = signal<OwnerBalance | null>(null);
  protected readonly settlements = signal<Settlement[] | null>(null);
  protected readonly method = signal('WAVE');
  protected readonly account = signal('');
  protected readonly holder = signal('');
  protected readonly methods = ['WAVE', 'ORANGE_MONEY', 'FREE_MONEY', 'VIREMENT'];
  protected readonly saved = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('finances.metaTitle'));
    this.balances.getOwnerBalance().subscribe({ next: (value) => this.balance.set(value) });
    this.settlementsApi.listMySettlements().subscribe({
      next: (list) => this.settlements.set(list),
      error: () => this.settlements.set([]),
    });
    this.balances.getPayoutAccount().subscribe({
      next: (value) => {
        this.method.set(value.method ?? 'WAVE');
        this.account.set(value.account ?? '');
        this.holder.set(value.holderName ?? '');
      },
      error: () => undefined,
    });
  }

  protected save(): void {
    this.error.set(null);
    this.saved.set(false);
    this.balances
      .savePayoutAccount({
        method: this.method(),
        account: this.account(),
        holderName: this.holder() || undefined,
      })
      .subscribe({
        next: () => this.saved.set(true),
        error: (failure) => {
          const code = problemCode(failure);
          this.error.set(errorMessage(this.translate, code));
        },
      });
  }

  /** F-PRO-63 : l'historique, pour le comptable. */
  protected exportCsv(): void {
    const label = (key: string) => this.translate.instant(`finances.csv.${key}`);
    downloadCsv(
      'reglements.csv',
      toCsv(
        ['date', 'direction', 'amount', 'method', 'reference', 'note', 'reversed'].map(label),
        (this.settlements() ?? []).map((item) => [
          new Date(item.createdAt).toLocaleString('fr-FR', { timeZone: 'Africa/Dakar' }),
          this.translate.instant(`finances.direction.${item.direction}`),
          item.amount,
          item.method,
          item.reference ?? '',
          item.note ?? '',
          this.translate.instant(item.reversed ? 'finances.yes' : 'finances.no'),
        ]),
      ),
    );
  }
}
