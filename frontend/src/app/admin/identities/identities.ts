import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { AdminIdentityService, Identity, IdentityDocument } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { openBlob } from '../../shared/files/open-blob';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';

/** F-ADM-12 : les pièces d'identité et les permis à contrôler, la plus ancienne attente d'abord. */
@Component({
  selector: 'pm-admin-identities',
  imports: [Badge, Button, DatePipe, FormsModule, TranslatePipe],
  templateUrl: './identities.html',
  styleUrl: './identities.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminIdentities {
  private readonly api = inject(AdminIdentityService);
  private readonly translate = inject(TranslateService);

  protected readonly clients = signal<Identity[] | null>(null);
  protected readonly total = signal(0);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  /** Pièce en cours de refus, en attente de son motif. */
  protected readonly rejecting = signal<string | null>(null);
  protected readonly reason = signal('');

  constructor() {
    inject(Title).setTitle(this.translate.instant('adminIdentity.metaTitle'));
    this.load();
  }

  private load(): void {
    this.api.listPendingIdentities().subscribe({
      next: (page) => {
        this.clients.set(page.content ?? []);
        this.total.set(page.totalElements ?? 0);
      },
      error: (failure: unknown) => this.fail(failure),
    });
  }

  protected view(client: Identity, document: IdentityDocument): void {
    this.error.set(null);
    openBlob(this.api.downloadIdentityDocument(client.userId, document.id), (failure) =>
      this.fail(failure),
    );
  }

  protected approve(client: Identity, document: IdentityDocument): void {
    this.decide(this.api.approveIdentityDocument(client.userId, document.id));
  }

  protected askReason(document: IdentityDocument): void {
    this.reason.set('');
    this.rejecting.set(document.id);
  }

  protected reject(client: Identity, document: IdentityDocument): void {
    this.decide(
      this.api.rejectIdentityDocument(client.userId, document.id, { reason: this.reason().trim() }),
    );
  }

  private decide(call: Observable<Identity>): void {
    this.error.set(null);
    this.busy.set(true);
    call.subscribe({
      next: () => {
        this.busy.set(false);
        this.rejecting.set(null);
        this.load();
      },
      error: (failure: unknown) => {
        this.fail(failure);
        this.load();
      },
    });
  }

  private fail(failure: unknown): void {
    this.busy.set(false);
    this.error.set(errorMessage(this.translate, problemCode(failure)));
  }
}
