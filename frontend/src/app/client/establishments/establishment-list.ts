import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Establishment, MyEstablishmentsService } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';

/** F-PRO-03 : les établissements du compte, chacun validé séparément. */
@Component({
  selector: 'pm-establishment-list',
  imports: [Button, RouterLink, TranslatePipe],
  templateUrl: './establishment-list.html',
  styleUrl: './establishments.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EstablishmentList {
  protected readonly items = signal<readonly Establishment[] | null>(null);
  protected readonly failure = signal<string | null>(null);

  constructor() {
    const translate = inject(TranslateService);
    inject(Title).setTitle(translate.instant('establishments.list.metaTitle'));
    inject(MyEstablishmentsService)
      .listMyEstablishments()
      .subscribe({
        next: (list) => this.items.set(list),
        error: (error: unknown) => this.failure.set(errorMessage(translate, problemCode(error))),
      });
  }
}
