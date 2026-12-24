import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ContentService } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';
import { slugify } from './slugify';

/**
 * F-ADM-51, SEO-21 : écrire une page ou un guide. Seul le titre est obligatoire ; l'adresse d'un nouveau guide se
 * préremplit d'après le titre tant qu'on ne l'a pas modifiée.
 */
@Component({
  selector: 'pm-admin-page-edit',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './admin-page-edit.html',
  styleUrl: '../users/users.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminPageEdit {
  private readonly api = inject(ContentService);
  private readonly translate = inject(TranslateService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private id = 'nouveau';

  /**
   * Après la création, l'adresse passe de `nouveau` à l'identifiant sans que le composant soit recréé : l'identifiant
   * se relit à chaque changement d'adresse, sinon un second « Enregistrer » créerait un doublon au lieu de modifier.
   */
  protected readonly creating = signal(true);
  protected readonly notice = signal<string | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly form = new FormGroup({
    title: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    slug: new FormControl('', { nonNullable: true }),
    body: new FormControl('', { nonNullable: true }),
    published: new FormControl(false, { nonNullable: true }),
  });
  private slugTouched = false;
  private loaded = false;

  constructor() {
    inject(Title).setTitle(this.translate.instant('admin.pages.metaTitle'));
    this.form.controls.title.valueChanges.subscribe((title) => {
      if (this.creating() && !this.slugTouched) {
        this.form.controls.slug.setValue(slugify(title), { emitEvent: false });
      }
    });
    this.route.paramMap.subscribe((params) => {
      const next = params.get('id') ?? 'nouveau';
      // Une même adresse émise deux fois ne doit pas effacer ce que l'administrateur est en train de saisir.
      if (this.loaded && next === this.id) {
        return;
      }
      this.loaded = true;
      this.id = next;
      this.creating.set(this.id === 'nouveau');
      this.notice.set(null);
      this.failure.set(null);
      if (this.creating()) {
        this.slugTouched = false;
        this.form.reset();
        return;
      }
      this.api.getAdminPage(this.id).subscribe({
        next: (page) =>
          this.form.setValue({
            title: page.title,
            slug: page.slug,
            body: page.body,
            published: page.published,
          }),
        error: (error: unknown) => this.fail(error),
      });
    });
  }

  protected touchSlug(): void {
    this.slugTouched = true;
  }

  protected save(): void {
    this.notice.set(null);
    this.failure.set(null);
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    if (this.creating()) {
      this.api
        .createGuide({
          title: value.title,
          slug: value.slug || undefined,
          body: value.body,
          published: value.published,
        })
        .subscribe({
          next: (page) => void this.router.navigate(['/admin/pages', page.id]),
          error: (error: unknown) => this.fail(error),
        });
      return;
    }
    this.api
      .updateAdminPage(this.id, {
        title: value.title,
        body: value.body,
        published: value.published,
      })
      .subscribe({
        next: () => this.notice.set(this.translate.instant('admin.pages.saved')),
        error: (error: unknown) => this.fail(error),
      });
  }

  private fail(error: unknown): void {
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
