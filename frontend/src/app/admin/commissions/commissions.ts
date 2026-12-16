import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import {
  AdminCommissionRatesService,
  AdminParkingsService,
  AdminParkingSummary,
  CommissionRate,
  CommissionRateRequest,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';
import { toBasisPoints, toPercent } from './percent';

type Type = `${CommissionRate['transactionType']}`;

/** F-ADM-31 : taux par défaut, taux particulier d'un établissement, historique. Saisie en pourcentage. */
@Component({
  selector: 'pm-admin-commissions',
  imports: [Badge, Button, DatePipe, FcfaPipe, FormsModule, TranslatePipe],
  templateUrl: './commissions.html',
  styleUrl: '../admin-pages.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminCommissions {
  private readonly api = inject(AdminCommissionRatesService);
  private readonly translate = inject(TranslateService);

  protected readonly types: Type[] = ['LOCATION', 'SERVICE_FEE', 'VENTE', 'PLACE', 'IMPORT'];
  protected readonly percent = toPercent;

  protected type: Type = 'LOCATION';
  protected parkingId = '';
  protected rate = '';
  protected cap = '';
  protected date = '';

  protected readonly rates = signal<CommissionRate[] | null>(null);
  protected readonly parkings = signal<AdminParkingSummary[]>([]);
  protected readonly history = signal(false);
  protected readonly busy = signal(false);
  protected readonly removing = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly saved = signal(false);

  constructor() {
    inject(Title).setTitle(this.translate.instant('adminRates.metaTitle'));
    inject(AdminParkingsService)
      .searchParkings(undefined, 'VALIDE', 0, 100)
      .subscribe({ next: (page) => this.parkings.set(page.content ?? []) });
    this.load();
  }

  protected toggleHistory(checked: boolean): void {
    this.history.set(checked);
    this.load();
  }

  private load(): void {
    this.api.listCommissionRates(undefined, undefined, this.history()).subscribe({
      next: (list) => this.rates.set(list),
      error: (failure: unknown) => this.fail(failure),
    });
  }

  protected removable(rate: CommissionRate): boolean {
    return rate.status === 'SCHEDULED' || (rate.status === 'ACTIVE' && !!rate.parkingId);
  }

  protected create(): void {
    this.saved.set(false);
    const points = toBasisPoints(this.rate);
    if (points === null) {
      this.error.set(this.translate.instant('adminRates.invalidRate'));
      return;
    }
    const cap = this.type === 'VENTE' ? String(this.cap ?? '').replace(/\s/g, '') : '';
    if (cap && !/^[1-9]\d*$/.test(cap)) {
      this.error.set(this.translate.instant('adminRates.invalidCap'));
      return;
    }
    const request: CommissionRateRequest = {
      transactionType: this.type as CommissionRateRequest['transactionType'],
      rateBp: points,
      ...(this.parkingId ? { parkingId: this.parkingId } : {}),
      ...(cap ? { cap: Number(cap) } : {}),
      // Dakar est en UTC toute l'année : minuit à Dakar est minuit UTC.
      ...(this.date ? { effectiveFrom: `${this.date}T00:00:00Z` } : {}),
    };
    this.run(this.api.createCommissionRate(request), () => {
      this.rate = '';
      this.cap = '';
      this.date = '';
      this.saved.set(true);
    });
  }

  protected remove(rate: CommissionRate): void {
    this.saved.set(false);
    this.run(this.api.removeCommissionRate(rate.id), () => this.removing.set(null));
  }

  private run(call: Observable<unknown>, done: () => void): void {
    this.error.set(null);
    this.busy.set(true);
    call.subscribe({
      next: () => {
        this.busy.set(false);
        done();
        this.load();
      },
      error: (failure: unknown) => this.fail(failure),
    });
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    this.error.set(errorMessage(this.translate, problemCode(failure)));
  }
}
