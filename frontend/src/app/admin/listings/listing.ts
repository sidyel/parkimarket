import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { AdminListingsService, Listing } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FcfaPipe } from '../../shared/pipes/fcfa.pipe';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

type Action =
  'approve' | 'reject' | 'correction' | 'approveChange' | 'rejectChange' | 'suspend' | 'reactivate';

/** F-ADM-20 : modérer une annonce ou sa modification. */
@Component({
  selector: 'pm-admin-listing',
  imports: [Button, FcfaPipe, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './listing.html',
  styleUrl: '../users/users.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminListing {
  private readonly api = inject(AdminListingsService);
  private readonly translate = inject(TranslateService);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id')!;

  protected readonly listing = signal<Listing | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly reason = new FormControl('', { nonNullable: true });

  constructor() {
    inject(Title).setTitle(this.translate.instant('admin.listing.metaTitle'));
    this.load();
  }

  protected act(action: Action): void {
    const current = this.listing();
    if (!current || this.busy()) {
      return;
    }
    const version = current.version;
    const reason = this.reason.value.trim();
    const needsReason = ['reject', 'correction', 'rejectChange', 'suspend'].includes(action);
    if (needsReason && !reason) {
      this.failure.set(this.translate.instant('admin.listing.reasonMissing'));
      return;
    }
    const calls: Record<Action, () => Observable<Listing>> = {
      approve: () => this.api.approveListing(current.id, { version }),
      reject: () => this.api.rejectListing(current.id, { version, reason }),
      correction: () => this.api.requestListingCorrection(current.id, { version, reason }),
      approveChange: () => this.api.approveListingChange(current.id, { version }),
      rejectChange: () => this.api.rejectListingChange(current.id, { version, reason }),
      suspend: () => this.api.suspendAdminListing(current.id, { version, reason }),
      reactivate: () => this.api.reactivateListing(current.id, { version }),
    };
    this.failure.set(null);
    this.busy.set(true);
    calls[action]().subscribe({
      next: (listing) => {
        this.busy.set(false);
        this.reason.setValue('');
        this.listing.set(listing);
      },
      error: (error: unknown) => {
        this.fail(error);
        // Modifiée entre-temps : on montre la version actuelle.
        this.load(true);
      },
    });
  }

  private load(keepFailure = false): void {
    this.api.getAdminListing(this.id).subscribe({
      next: (listing) => {
        this.listing.set(listing);
        if (!keepFailure) {
          this.failure.set(null);
        }
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
