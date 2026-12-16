import { DatePipe, JsonPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminAuditService, AuditLogPage } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';

/** F-ADM-53 : qui a fait quoi, quand, avec les valeurs avant et après. */
@Component({
  selector: 'pm-admin-audit',
  imports: [Button, DatePipe, FormsModule, JsonPipe, TranslatePipe],
  template: `
    <section class="adm" aria-labelledby="audit-title">
      <h1 id="audit-title" class="heading-1">{{ 'adminAudit.title' | translate }}</h1>
      <form class="adm__filters" (ngSubmit)="load(1)">
        <label class="adm__field">
          <span>{{ 'adminAudit.action' | translate }}</span>
          <input class="pm-input" name="action" data-audit-action [(ngModel)]="action" />
        </label>
        <label class="adm__field">
          <span>{{ 'adminAudit.entity' | translate }}</span>
          <input class="pm-input" name="entity" [(ngModel)]="entity" />
        </label>
        <label class="adm__field">
          <span>{{ 'adminAudit.from' | translate }}</span>
          <input class="pm-input" type="date" name="from" [(ngModel)]="from" />
        </label>
        <label class="adm__field">
          <span>{{ 'adminAudit.to' | translate }}</span>
          <input class="pm-input" type="date" name="to" [(ngModel)]="to" />
        </label>
        <div class="adm__actions">
          <button pmButton variant="primary" type="submit">
            {{ 'adminAudit.filter' | translate }}
          </button>
        </div>
      </form>
      @if (error(); as message) {
        <p class="adm__error" role="alert">{{ message }}</p>
      }
      @if (result(); as found) {
        @if (found.items.length === 0) {
          <p>{{ 'adminAudit.empty' | translate }}</p>
        } @else {
          <div class="adm__scroll">
            <table class="adm__table">
              <thead>
                <tr>
                  <th scope="col">{{ 'adminAudit.when' | translate }}</th>
                  <th scope="col">{{ 'adminAudit.who' | translate }}</th>
                  <th scope="col">{{ 'adminAudit.action' | translate }}</th>
                  <th scope="col">{{ 'adminAudit.entity' | translate }}</th>
                  <th scope="col">{{ 'adminAudit.values' | translate }}</th>
                </tr>
              </thead>
              <tbody>
                @for (row of found.items; track row.id) {
                  <tr data-audit-row>
                    <td class="adm__num">
                      {{ row.createdAt | date: 'dd/MM/yyyy HH:mm' : 'Africa/Dakar' }}
                    </td>
                    <td>{{ row.actorName || ('adminAudit.system' | translate) }}</td>
                    <th scope="row">{{ row.action }}</th>
                    <td>{{ row.entityType }}</td>
                    <td>
                      @if (row.before || row.after) {
                        <details>
                          <summary>{{ 'adminAudit.show' | translate }}</summary>
                          @if (row.before) {
                            <p class="adm__muted">{{ 'adminAudit.before' | translate }}</p>
                            <pre class="adm__json">{{ row.before | json }}</pre>
                          }
                          @if (row.after) {
                            <p class="adm__muted">{{ 'adminAudit.after' | translate }}</p>
                            <pre class="adm__json">{{ row.after | json }}</pre>
                          }
                        </details>
                      }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <div class="adm__actions">
            <button
              pmButton
              variant="secondary"
              size="sm"
              type="button"
              [disabled]="found.page <= 1"
              (click)="load(found.page - 1)"
            >
              {{ 'adminAudit.previous' | translate }}
            </button>
            <span>{{
              'adminAudit.page' | translate: { page: found.page, pages: pages(found) }
            }}</span>
            <button
              pmButton
              variant="secondary"
              size="sm"
              type="button"
              [disabled]="found.page >= pages(found)"
              (click)="load(found.page + 1)"
            >
              {{ 'adminAudit.next' | translate }}
            </button>
          </div>
        }
      } @else if (!error()) {
        <p role="status">{{ 'establishments.loading' | translate }}</p>
      }
    </section>
  `,
  styleUrl: '../admin-pages.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminAudit {
  private readonly api = inject(AdminAuditService);
  private readonly translate = inject(TranslateService);

  protected action = '';
  protected entity = '';
  protected from = '';
  protected to = '';

  protected readonly result = signal<AuditLogPage | null>(null);
  protected readonly error = signal<string | null>(null);
  private request = 0;

  constructor() {
    inject(Title).setTitle(this.translate.instant('adminAudit.metaTitle'));
    this.load(1);
  }

  protected load(page: number): void {
    const mine = ++this.request;
    this.error.set(null);
    this.api
      .listAuditLogs(
        undefined,
        this.action.trim() || undefined,
        this.entity.trim() || undefined,
        this.from ? `${this.from}T00:00:00Z` : undefined,
        this.to ? this.dayAfter(this.to) : undefined,
        page,
      )
      .subscribe({
        next: (found) => {
          if (mine === this.request) {
            this.result.set(found);
          }
        },
        error: (failure: unknown) =>
          this.error.set(errorMessage(this.translate, problemCode(failure))),
      });
  }

  protected pages(found: AuditLogPage): number {
    return Math.max(1, Math.ceil(found.total / found.pageSize));
  }

  /** La date de fin est incluse ; l'API attend une borne exclue. */
  private dayAfter(day: string): string {
    const date = new Date(`${day}T00:00:00Z`);
    date.setUTCDate(date.getUTCDate() + 1);
    return date.toISOString();
  }
}
