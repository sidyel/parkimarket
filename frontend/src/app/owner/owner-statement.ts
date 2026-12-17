import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { OwnerStatementsService, Statement } from '../api';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';
import { FcfaPipe } from '../shared/pipes/fcfa.pipe';
import { Button } from '../shared/ui/button/button';
import { downloadCsv, toCsv } from '../shared/csv/csv';
import { saveFile } from '../shared/utils/save-file';
import { OwnerContext } from './owner-context';

/** F-PRO-61 : relevé de l'établissement choisi, avec commission et net, en CSV et en PDF. */
@Component({
  selector: 'pm-owner-statement',
  imports: [Button, DatePipe, FcfaPipe, FormsModule, TranslatePipe],
  template: `
    <section class="st" aria-labelledby="statement-title">
      <h2 id="statement-title" class="heading-2">{{ 'statement.title' | translate }}</h2>
      <div class="st__period">
        <label>
          <span>{{ 'statement.from' | translate }}</span>
          <input
            class="pm-input"
            type="date"
            [ngModel]="from()"
            (ngModelChange)="from.set($event)"
          />
        </label>
        <label>
          <span>{{ 'statement.to' | translate }}</span>
          <input class="pm-input" type="date" [ngModel]="to()" (ngModelChange)="to.set($event)" />
        </label>
      </div>
      @if (error(); as message) {
        <p class="st__error" role="alert">{{ message }}</p>
      }
      @if (data(); as s) {
        <dl class="st__totals" data-statement-totals>
          <div>
            <dt>{{ 'statement.gross' | translate }}</dt>
            <dd>{{ s.gross | fcfa }}</dd>
          </div>
          <div>
            <dt>{{ 'statement.commission' | translate }}</dt>
            <dd>{{ s.commission | fcfa }}</dd>
          </div>
          <div>
            <dt>{{ 'statement.net' | translate }}</dt>
            <dd>{{ s.net | fcfa }}</dd>
          </div>
        </dl>
        @if (s.lines.length === 0) {
          <p class="st__muted">{{ 'statement.empty' | translate }}</p>
        }
        <ul class="st__list">
          @for (line of s.lines; track line.payment) {
            <li>
              <span
                >{{ line.date | date: 'dd/MM/yyyy' : 'Africa/Dakar' }} · {{ line.reservation }} ·
                {{ 'paymentHistory.channel.' + line.channel | translate }}</span
              >
              <span class="st__muted">{{
                'statement.line'
                  | translate
                    : {
                        gross: line.gross | fcfa,
                        commission: line.commission | fcfa,
                        net: line.net | fcfa,
                      }
              }}</span>
            </li>
          }
        </ul>
        <div class="st__actions">
          <button
            pmButton
            variant="secondary"
            size="sm"
            type="button"
            [disabled]="s.lines.length === 0"
            (click)="csv(s)"
          >
            {{ 'statement.csv' | translate }}
          </button>
          <button pmButton variant="secondary" size="sm" type="button" (click)="pdf()">
            {{ 'statement.pdf' | translate }}
          </button>
        </div>
      }
    </section>
  `,
  styles: `
    .st {
      display: grid;
      gap: var(--space-3);
    }

    .st h2,
    .st p,
    .st dd {
      margin: 0;
    }

    .st__period,
    .st__totals {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(min(150px, 100%), 1fr));
      gap: var(--space-3);
      margin: 0;
    }

    .st__period label {
      display: grid;
      gap: var(--space-1);
      min-width: 0;
    }

    .st__totals dt,
    .st__muted {
      color: var(--ink-muted);
    }

    .st__totals dd {
      font-weight: 600;
      font-variant-numeric: tabular-nums;
    }

    .st__error {
      padding: var(--space-3) var(--space-4);
      border-radius: var(--radius-md);
      background: var(--danger-soft);
      color: var(--danger);
    }

    .st__list {
      display: grid;
      gap: var(--space-2);
      margin: 0;
      padding: 0;
      list-style: none;
    }

    .st__list li {
      display: grid;
      gap: var(--space-1);
      padding: var(--space-2) var(--space-3);
      border: 1px solid var(--line);
      border-radius: var(--radius-md);
      overflow-wrap: anywhere;
    }

    .st__actions {
      display: flex;
      flex-wrap: wrap;
      gap: var(--space-2);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerStatement {
  private readonly api = inject(OwnerStatementsService);
  private readonly context = inject(OwnerContext);
  private readonly translate = inject(TranslateService);

  protected readonly to = signal(new Date().toISOString().slice(0, 10));
  protected readonly from = signal(`${new Date().toISOString().slice(0, 7)}-01`);
  protected readonly data = signal<Statement | null>(null);
  protected readonly error = signal<string | null>(null);

  constructor() {
    effect((onCleanup) => {
      const parkingId = this.context.selectedId();
      this.data.set(null);
      this.error.set(null);
      if (!parkingId) {
        return;
      }
      const call = this.api
        .getParkingStatement(parkingId, this.from() || undefined, this.to() || undefined)
        .subscribe({
          next: (found) => this.data.set(found),
          error: (failure: unknown) =>
            this.error.set(errorMessage(this.translate, problemCode(failure))),
        });
      onCleanup(() => call.unsubscribe());
    });
  }

  protected csv(statement: Statement): void {
    const label = (key: string) => this.translate.instant(`statement.${key}`);
    downloadCsv(
      'releve.csv',
      toCsv(
        ['date', 'reservation', 'payment', 'channel', 'gross', 'commission', 'net'].map(label),
        statement.lines.map((line) => [
          new Date(line.date).toLocaleDateString('fr-FR', { timeZone: 'Africa/Dakar' }),
          line.reservation,
          line.payment,
          this.translate.instant(`paymentHistory.channel.${line.channel}`),
          line.gross,
          line.commission,
          line.net,
        ]),
      ),
    );
  }

  protected pdf(): void {
    const parkingId = this.context.selectedId();
    if (!parkingId) {
      return;
    }
    this.api
      .downloadParkingStatement(parkingId, this.from() || undefined, this.to() || undefined)
      .subscribe({
        next: (file) => saveFile(file, 'releve.pdf'),
        error: () => this.error.set(this.translate.instant('statement.pdfError')),
      });
  }
}
