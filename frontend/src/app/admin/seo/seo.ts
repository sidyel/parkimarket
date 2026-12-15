import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { SeoConfig, SeoService } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

/** SEO-03 : l'administrateur règle l'adresse du site et les modèles de titres et de descriptions. */
@Component({
  selector: 'pm-admin-seo',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, TranslatePipe],
  templateUrl: './seo.html',
  styleUrl: '../users/users.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminSeo {
  private readonly api = inject(SeoService);
  private readonly translate = inject(TranslateService);

  protected readonly keys = signal<readonly string[]>([]);
  protected readonly notice = signal<string | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly form = new FormGroup({
    siteUrl: new FormControl('', { nonNullable: true }),
    siteName: new FormControl('', { nonNullable: true }),
    templates: new FormGroup<Record<string, FormControl<string>>>({}),
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('admin.seo.metaTitle'));
    this.api.getSeo().subscribe({
      next: (config) => this.fill(config),
      error: (error: unknown) => this.fail(error),
    });
  }

  protected save(): void {
    this.notice.set(null);
    this.failure.set(null);
    const value = this.form.getRawValue();
    this.api
      .updateSeo({ siteUrl: value.siteUrl, siteName: value.siteName, templates: value.templates })
      .subscribe({
        next: (config) => {
          this.fill(config);
          this.notice.set(this.translate.instant('admin.seo.saved'));
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  private fill(config: SeoConfig): void {
    const keys = Object.keys(config.templates);
    const group = this.form.controls.templates;
    for (const key of keys) {
      if (!group.contains(key)) {
        group.addControl(key, new FormControl('', { nonNullable: true }));
      }
    }
    this.keys.set(keys);
    this.form.setValue({
      siteUrl: config.siteUrl,
      siteName: config.siteName,
      templates: config.templates,
    });
  }

  private fail(error: unknown): void {
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
