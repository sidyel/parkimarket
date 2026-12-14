import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminParkingsService, PageResponseAdminParkingSummary } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

type Status = 'EN_ATTENTE_VALIDATION' | 'VALIDE' | 'REFUSE' | 'SUSPENDU';

/** F-ADM-11 : recherche des établissements. L'API refuse tout accès non administrateur (SEC-03). */
@Component({
  selector: 'pm-admin-parkings',
  imports: [Button, DatePipe, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './parkings.html',
  styleUrl: '../users/users.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminParkings {
  private readonly api = inject(AdminParkingsService);
  private readonly translate = inject(TranslateService);

  protected readonly statuses: readonly Status[] = [
    'EN_ATTENTE_VALIDATION',
    'VALIDE',
    'REFUSE',
    'SUSPENDU',
  ];
  protected readonly form = new FormGroup({
    q: new FormControl('', { nonNullable: true }),
    status: new FormControl<Status | ''>('', { nonNullable: true }),
  });
  protected readonly result = signal<PageResponseAdminParkingSummary | null>(null);
  protected readonly failure = signal<string | null>(null);
  /** Critères de la liste affichée : les pages suivantes les reprennent. */
  private criteria = this.form.getRawValue();

  constructor() {
    inject(Title).setTitle(this.translate.instant('admin.parkings.metaTitle'));
    this.show(0);
  }

  protected search(): void {
    this.criteria = this.form.getRawValue();
    this.show(0);
  }

  protected show(page: number): void {
    this.failure.set(null);
    const { q, status } = this.criteria;
    this.api.searchParkings(q.trim() || undefined, status || undefined, page).subscribe({
      next: (result) => this.result.set(result),
      error: (error: unknown) => this.failure.set(errorMessage(this.translate, problemCode(error))),
    });
  }
}
