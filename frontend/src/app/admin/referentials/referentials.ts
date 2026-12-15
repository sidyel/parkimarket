import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminReferentialsService, ReferentialItem, ReferentialsService } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { Button } from '../../shared/ui/button/button';
import { Field } from '../../shared/ui/field/field';
import { FieldControl } from '../../shared/ui/field/field-control';

export type ReferentialType =
  'categories' | 'brands' | 'models' | 'cities' | 'districts' | 'equipments';

const TYPES: readonly ReferentialType[] = [
  'brands',
  'models',
  'categories',
  'cities',
  'districts',
  'equipments',
];
/** Référentiel dont chaque élément dépend. */
const PARENTS: Partial<Record<ReferentialType, ReferentialType>> = {
  models: 'brands',
  districts: 'cities',
};

/** F-ADM-23 : référentiels. L'API refuse tout accès non administrateur (SEC-03). */
@Component({
  selector: 'pm-admin-referentials',
  imports: [Button, Field, FieldControl, ReactiveFormsModule, TranslatePipe],
  templateUrl: './referentials.html',
  styleUrl: './referentials.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminReferentials {
  private readonly reader = inject(ReferentialsService);
  private readonly writer = inject(AdminReferentialsService);
  private readonly translate = inject(TranslateService);

  protected readonly types = TYPES;
  protected readonly type = signal<ReferentialType>('brands');
  protected readonly items = signal<readonly ReferentialItem[] | null>(null);
  protected readonly parents = signal<readonly ReferentialItem[]>([]);
  protected readonly categories = signal<readonly ReferentialItem[]>([]);
  protected readonly parentId = signal('');
  protected readonly edited = signal<ReferentialItem | null>(null);
  protected readonly toDelete = signal<string | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly sending = signal(false);

  protected readonly parentType = computed(() => PARENTS[this.type()] ?? null);

  protected readonly form = new FormGroup({
    name: new FormControl('', { nonNullable: true }),
    categoryId: new FormControl('', { nonNullable: true }),
    region: new FormControl('', { nonNullable: true }),
    seats: new FormControl('', { nonNullable: true }),
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('admin.referentials.metaTitle'));
    this.open('brands');
  }

  protected open(type: ReferentialType): void {
    this.type.set(type);
    this.items.set(null);
    this.parents.set([]);
    this.parentId.set('');
    this.cancel();
    const parent = PARENTS[type];
    if (type === 'models') {
      this.reader.listReferential('categories').subscribe((list) => this.categories.set(list));
    }
    if (parent) {
      this.reader.listReferential(parent).subscribe((list) => {
        this.parents.set(list);
        this.parentId.set(list[0]?.id ?? '');
        this.load();
      });
    } else {
      this.load();
    }
  }

  protected choose(parentId: string): void {
    this.parentId.set(parentId);
    this.items.set(null);
    this.cancel();
    this.load();
  }

  protected load(): void {
    const type = this.type();
    this.reader.listReferential(type, this.parentId() || undefined).subscribe({
      next: (list) => {
        // Une réponse arrivée après un changement d'onglet est ignorée.
        if (type === this.type()) {
          this.items.set(list);
        }
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  protected edit(item: ReferentialItem): void {
    this.cancel();
    this.edited.set(item);
    this.form.setValue({
      name: item.name,
      categoryId: item.categoryId ?? '',
      region: item.region ?? '',
      seats: item.seats ? String(item.seats) : '',
    });
  }

  protected cancel(): void {
    this.edited.set(null);
    this.toDelete.set(null);
    this.failure.set(null);
    this.form.reset();
  }

  protected save(): void {
    if (this.sending()) {
      return;
    }
    const { name, categoryId, region, seats } = this.form.getRawValue();
    const body = {
      name,
      parentId: this.parentId() || undefined,
      categoryId: categoryId || undefined,
      region: region || undefined,
      seats: seats ? Number(seats) : undefined,
    };
    const item = this.edited();
    this.sending.set(true);
    this.failure.set(null);
    const request = item
      ? this.writer.updateReferential(this.type(), item.id, body)
      : this.writer.createReferential(this.type(), body);
    request.subscribe({
      next: () => {
        this.sending.set(false);
        this.cancel();
        this.load();
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  protected remove(item: ReferentialItem): void {
    this.failure.set(null);
    this.writer.deleteReferential(this.type(), item.id).subscribe({
      next: () => {
        this.cancel();
        this.load();
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  protected categoryName(id: string | undefined): string {
    return this.categories().find((category) => category.id === id)?.name ?? '';
  }

  private fail(error: unknown): void {
    this.sending.set(false);
    this.toDelete.set(null);
    this.failure.set(errorMessage(this.translate, problemCode(error)));
  }
}
