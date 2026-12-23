import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ProfileOptions, ProfileService } from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { IdentityDocuments } from '../identity/identity-documents';
import { Button } from '../../shared/ui/button/button';
import { EmailSection } from './email-section';
import { DeleteAccountSection } from './delete-account-section';
import { PhotoSection } from './photo-section';
import { ProfileSection } from './profile-section';

/** F-CLI-04 : mon compte. Les droits sont contrôlés par l'API (SEC-03). */
@Component({
  selector: 'pm-account',
  imports: [
    Button,
    EmailSection,
    IdentityDocuments,
    DeleteAccountSection,
    PhotoSection,
    ProfileSection,
    RouterLink,
    TranslatePipe,
  ],
  templateUrl: './account.html',
  styleUrls: ['../../public/auth/auth.scss', './account.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Account {
  private readonly session = inject(AuthSession);
  protected readonly user = this.session.user;
  protected readonly isOwner = computed(
    () => this.session.hasRole('OWNER') || this.session.hasRole('MANAGER'),
  );
  protected readonly options = signal<ProfileOptions | null>(null);

  constructor() {
    inject(Title).setTitle(inject(TranslateService).instant('account.metaTitle'));
    inject(ProfileService)
      .getProfileOptions()
      .subscribe({ next: (options) => this.options.set(options), error: () => undefined });
  }
}
