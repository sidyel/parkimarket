import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  AdminSettlementsService,
  Settlement,
  SettlementInputDirectionEnum,
  SettlementInputMethodEnum,
  SettlementPreview,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Button } from '../../shared/ui/button/button';

/**
 * F-ADM-33, F-ADM-34 : régler un propriétaire en une fois. Le sens et le montant viennent du solde net ;
 * sens, montant et moyen sont obligatoires (ils fixent l'écriture), la référence et la note sont
 * facultatives. Un règlement enregistré ne se modifie jamais : on le corrige par un règlement inverse.
 */
@Component({
  selector: 'pm-admin-owner-settlement',
  imports: [Button, DatePipe, FcfaPipe, FormsModule, RouterLink, TranslatePipe],
  templateUrl: './owner-settlement.html',
  styleUrl: './finances.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminOwnerSettlement {
  private readonly api = inject(AdminSettlementsService);
  private readonly translate = inject(TranslateService);
  private readonly ownerId = inject(ActivatedRoute).snapshot.paramMap.get('ownerId') ?? '';

  protected readonly preview = signal<SettlementPreview | null>(null);
  protected readonly history = signal<Settlement[] | null>(null);
  protected readonly methods = Object.values(SettlementInputMethodEnum);
  protected readonly method = signal<SettlementInputMethodEnum>(SettlementInputMethodEnum.Virement);
  protected readonly reference = signal('');
  protected readonly note = signal('');
  protected readonly reversing = signal<string | null>(null);
  protected readonly reason = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);

  constructor() {
    inject(Title).setTitle(this.translate.instant('adminFinances.metaTitle'));
    this.load();
  }

  private load(): void {
    this.api.previewSettlement(this.ownerId).subscribe({
      next: (value) => {
        this.preview.set(value);
        // Rien à verser : les deux dettes se compensent, ou c'est la seule écriture possible.
        this.method.set(
          value.amount === 0
            ? SettlementInputMethodEnum.Compensation
            : SettlementInputMethodEnum.Virement,
        );
      },
    });
    this.api
      .listOwnerSettlements(this.ownerId)
      .subscribe({ next: (list) => this.history.set(list), error: () => this.history.set([]) });
  }

  protected record(): void {
    const value = this.preview();
    if (!value) {
      return;
    }
    this.begin();
    this.api
      .recordSettlement(this.ownerId, {
        direction: value.direction as SettlementInputDirectionEnum,
        amount: value.amount,
        method: this.method(),
        reference: this.reference() || undefined,
        note: this.note() || undefined,
      })
      .subscribe({ next: () => this.done('recorded'), error: (failure) => this.fail(failure) });
  }

  protected reverse(id: string): void {
    this.begin();
    this.api.reverseSettlement(id, { reason: this.reason() }).subscribe({
      next: () => {
        this.reversing.set(null);
        this.reason.set('');
        this.done('reversed');
      },
      error: (failure) => this.fail(failure),
    });
  }

  private begin(): void {
    this.error.set(null);
    this.notice.set(null);
    this.busy.set(true);
  }

  private done(key: string): void {
    this.busy.set(false);
    this.notice.set(this.translate.instant(`adminFinances.${key}`));
    this.reference.set('');
    this.note.set('');
    this.load();
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    const code = problemCode(failure);
    const own = `adminFinances.errors.${code}`;
    this.error.set(
      this.translate.instant(own) !== own
        ? this.translate.instant(own)
        : errorMessage(this.translate, code),
    );
  }
}
