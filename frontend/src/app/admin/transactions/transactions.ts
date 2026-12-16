import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  AdminParkingsService,
  AdminParkingSummary,
  AdminTransaction,
  AdminTransactionPage,
  AdminTransactionsService,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { downloadCsv, toCsv } from '../../shared/csv/csv';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Button } from '../../shared/ui/button/button';

type TypeFilter = `${AdminTransaction['type']}` | '';
type ModeFilter = `${AdminTransaction['mode']}` | '';
type StatusFilter = `${AdminTransaction['status']}` | '';

/** F-ADM-30 : toutes les transactions, avec filtres et export CSV. */
@Component({
  selector: 'pm-admin-transactions',
  imports: [Button, DatePipe, FcfaPipe, FormsModule, TranslatePipe],
  templateUrl: './transactions.html',
  styleUrl: '../admin-pages.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminTransactions {
  private readonly api = inject(AdminTransactionsService);
  private readonly translate = inject(TranslateService);

  protected readonly types = ['LOCATION', 'PLACE', 'VENTE', 'ABONNEMENT', 'MISE_EN_AVANT', 'FRAIS'];
  protected readonly modes = ['EN_LIGNE', 'ESPECES'];
  protected readonly statuses = [
    'INITIE',
    'SUCCES',
    'ECHOUE',
    'ANNULE',
    'EN_ATTENTE_ESPECES',
    'ENCAISSE',
    'REMBOURSE',
    'PARTIELLEMENT_REMBOURSE',
  ];

  protected parkingId = '';
  protected from = '';
  protected to = '';
  protected type: TypeFilter = '';
  protected mode: ModeFilter = '';
  protected status: StatusFilter = '';

  protected readonly parkings = signal<AdminParkingSummary[]>([]);
  protected readonly result = signal<AdminTransactionPage | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  private request = 0;

  constructor() {
    inject(Title).setTitle(this.translate.instant('adminTransactions.metaTitle'));
    inject(AdminParkingsService)
      .searchParkings(undefined, undefined, 0, 100)
      .subscribe({ next: (page) => this.parkings.set(page.content ?? []) });
    this.load(1);
  }

  protected load(page: number): void {
    const mine = ++this.request;
    this.error.set(null);
    this.api
      .listTransactions(
        this.parkingId || undefined,
        this.from || undefined,
        this.to || undefined,
        this.type || undefined,
        this.mode || undefined,
        this.status || undefined,
        page,
      )
      .subscribe({
        next: (found) => {
          if (mine === this.request) {
            this.result.set(found);
          }
        },
        error: (failure: unknown) => this.fail(failure),
      });
  }

  protected pages(found: AdminTransactionPage): number {
    return Math.max(1, Math.ceil(found.total / found.pageSize));
  }

  protected exportCsv(): void {
    this.error.set(null);
    this.busy.set(true);
    this.api
      .exportTransactions(
        this.parkingId || undefined,
        this.from || undefined,
        this.to || undefined,
        this.type || undefined,
        this.mode || undefined,
        this.status || undefined,
      )
      .subscribe({
        next: (rows) => {
          this.busy.set(false);
          downloadCsv('transactions.csv', this.csv(rows));
        },
        error: (failure: unknown) => this.fail(failure),
      });
  }

  private csv(rows: AdminTransaction[]): string {
    const t = (key: string): string => this.translate.instant(`adminTransactions.${key}`);
    const headers = [
      'reference',
      'date',
      'parking',
      'client',
      'type',
      'mode',
      'status',
      'amount',
      'received',
      'refunded',
    ].map((key) => t(`column.${key}`));
    return toCsv(
      headers,
      rows.map((row) => [
        row.reference,
        row.createdAt.slice(0, 10),
        row.parkingName ?? '',
        row.clientName ?? '',
        t(`type.${row.type}`),
        t(`mode.${row.mode}`),
        t(`status.${row.status}`),
        row.amount,
        row.receivedAmount ?? '',
        row.refundedAmount,
      ]),
    );
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    this.error.set(errorMessage(this.translate, problemCode(failure)));
  }
}
