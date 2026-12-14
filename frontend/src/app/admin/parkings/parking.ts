import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { AdminParking, AdminParkingsService, EstablishmentDocument } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { openBlob } from '../../shared/files/open-blob';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

/** Décisions qui demandent un motif. */
type Reasoned = 'reject' | 'suspend' | 'unverify';

/** F-ADM-11, F-ADM-13 : dossier d'un établissement et décisions. */
@Component({
  selector: 'pm-admin-parking',
  imports: [Button, DatePipe, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './parking.html',
  styleUrl: '../users/users.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminParkingFile {
  private readonly api = inject(AdminParkingsService);
  private readonly translate = inject(TranslateService);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id')!;

  protected readonly detail = signal<AdminParking | null>(null);
  protected readonly asking = signal<Reasoned | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly reasonError = signal<string | undefined>(undefined);
  protected readonly form = new FormGroup({
    reason: new FormControl('', { nonNullable: true }),
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('admin.parkings.metaTitle'));
    this.load();
  }

  protected ask(decision: Reasoned): void {
    this.clear();
    this.form.reset();
    this.asking.set(decision);
  }

  protected cancel(): void {
    this.asking.set(null);
    this.clear();
  }

  protected approve(): void {
    this.run((version) => this.api.approveParking(this.id, { version }), 'approve');
  }

  protected reactivate(): void {
    this.run((version) => this.api.reactivateParking(this.id, { version }), 'reactivate');
  }

  protected verify(): void {
    this.run((version) => this.api.verifyParking(this.id, { version }), 'verify');
  }

  protected dismissCheck(): void {
    this.run((version) => this.api.dismissParkingCheck(this.id, { version }), 'dismiss');
  }

  protected confirm(): void {
    const decision = this.asking();
    const reason = this.form.controls.reason.value.trim();
    if (!decision) {
      return;
    }
    if (!reason) {
      this.reasonError.set(this.translate.instant('admin.users.reasonMissing'));
      return;
    }
    const calls = {
      reject: (version: number) => this.api.rejectParking(this.id, { version, reason }),
      suspend: (version: number) => this.api.suspendParking(this.id, { version, reason }),
      unverify: (version: number) => this.api.unverifyParking(this.id, { version, reason }),
    };
    this.run(calls[decision], decision);
  }

  protected open(document: EstablishmentDocument): void {
    this.failure.set(null);
    openBlob(this.api.downloadDocument(this.id, document.id), (error) => this.fail(error));
  }

  /** La version lue accompagne la décision : si le dossier a changé, l'API la refuse. */
  private run(call: (version: number) => Observable<AdminParking>, done: string): void {
    const fiche = this.detail();
    if (!fiche || this.busy()) {
      return;
    }
    this.clear();
    this.busy.set(true);
    call(fiche.version).subscribe({
      next: (updated) => {
        this.busy.set(false);
        this.asking.set(null);
        this.detail.set(updated);
        this.notice.set(this.translate.instant('admin.parkings.done.' + done));
      },
      error: (error: unknown) => {
        this.fail(error);
        // Recharge la fiche sans effacer le message.
        this.asking.set(null);
        this.load();
      },
    });
  }

  private load(): void {
    this.api.getParking(this.id).subscribe({
      next: (detail) => this.detail.set(detail),
      error: (error: unknown) => this.fail(error),
    });
  }

  private clear(): void {
    this.failure.set(null);
    this.notice.set(null);
    this.reasonError.set(undefined);
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
