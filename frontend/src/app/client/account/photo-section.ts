import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { Me, MeService, ProfileOptions } from '../../api';
import { AuthSession } from '../../core/auth/auth-session';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';

/** Photo de profil, JPEG ou PNG (F-CLI-04, SEC-06). */
@Component({
  selector: 'pm-photo-section',
  imports: [Button, TranslatePipe],
  templateUrl: './photo-section.html',
  styleUrls: ['../../public/auth/auth.scss', './account.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PhotoSection {
  private readonly api = inject(MeService);
  private readonly session = inject(AuthSession);
  private readonly translate = inject(TranslateService);

  readonly options = input<ProfileOptions | null>(null);

  protected readonly user = this.session.user;
  protected readonly initials = computed(() => {
    const user = this.user();
    return user ? `${user.firstName.charAt(0)}${user.lastName.charAt(0)}`.toUpperCase() : '';
  });
  protected readonly failure = signal<string | null>(null);
  protected readonly busy = signal(false);

  protected choose(input: HTMLInputElement): void {
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    const limit = this.options()?.photoMaxBytes;
    if (limit && file.size > limit) {
      this.failure.set(errorMessage(this.translate, 'FILE_TOO_LARGE'));
      return;
    }
    this.run(this.api.uploadPhoto(file));
  }

  protected remove(): void {
    this.run(this.api.deletePhoto());
  }

  private run(call: Observable<Me>): void {
    this.failure.set(null);
    this.busy.set(true);
    call.subscribe({
      next: (user) => {
        this.busy.set(false);
        this.session.update(user);
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.failure.set(errorMessage(this.translate, problemCode(error)));
      },
    });
  }
}
