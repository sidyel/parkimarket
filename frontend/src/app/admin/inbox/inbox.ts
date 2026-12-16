import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  AdminInbox,
  AdminInboxService,
  AdminListingsService,
  AdminVehiclesService,
  ListingInbox,
  VehicleInbox,
} from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { AdminAlerts } from './alerts/alerts';

/** F-ADM-02 : ce qui attend une décision. */
@Component({
  selector: 'pm-admin-inbox',
  imports: [AdminAlerts, DatePipe, RouterLink, TranslatePipe],
  templateUrl: './inbox.html',
  styleUrl: '../users/users.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Inbox {
  protected readonly inbox = signal<AdminInbox | null>(null);
  protected readonly vehicles = signal<VehicleInbox | null>(null);
  protected readonly listings = signal<ListingInbox | null>(null);
  protected readonly failure = signal<string | null>(null);

  constructor() {
    const translate = inject(TranslateService);
    inject(Title).setTitle(translate.instant('admin.inbox.metaTitle'));
    const fail = (error: unknown) => this.failure.set(errorMessage(translate, problemCode(error)));
    inject(AdminListingsService)
      .getListingInbox()
      .subscribe({ next: (inbox) => this.listings.set(inbox), error: fail });
    inject(AdminVehiclesService)
      .getVehicleInbox()
      .subscribe({ next: (inbox) => this.vehicles.set(inbox), error: fail });
    inject(AdminInboxService)
      .getInbox()
      .subscribe({
        next: (inbox) => this.inbox.set(inbox),
        error: fail,
      });
  }
}
