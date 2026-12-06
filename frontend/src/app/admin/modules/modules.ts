import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AdminFeatures, AdminFeaturesService, Features } from '../../api';
import { errorMessage } from '../../core/errors/error-message';
import { problemCode } from '../../core/errors/problem';
import { FeaturesService } from '../../core/features/features.service';
import { Button } from '../../shared/ui/button/button';

type ModuleName = keyof Features;
type Status = 'loading' | 'ready' | 'error';

/** Ordre d'affichage ; les textes viennent de `fr.json` (admin.modules.items). */
const MODULES: readonly ModuleName[] = [
  'paymentSecure',
  'paymentDirect',
  'subscriptions',
  'promotions',
  'tenders',
  'imports',
];

/** 9.7, F-ADM-53 : activation des modules. L'API refuse tout accès non administrateur (SEC-03). */
@Component({
  selector: 'pm-admin-modules',
  imports: [Button, TranslatePipe],
  templateUrl: './modules.html',
  styleUrls: ['../../public/auth/auth.scss', './modules.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminModules {
  private readonly api = inject(AdminFeaturesService);
  private readonly publicFeatures = inject(FeaturesService);
  private readonly translate = inject(TranslateService);

  protected readonly modules = MODULES;
  protected readonly status = signal<Status>('loading');
  protected readonly saved = signal<Features | null>(null);
  protected readonly draft = signal<Features | null>(null);
  /** Module → lot qui le construit, pour ceux dont le code n'existe pas encore. */
  protected readonly pending = signal<Record<string, number>>({});
  protected readonly failure = signal<string | null>(null);
  protected readonly sending = signal(false);
  protected readonly done = signal(false);

  protected readonly changed = computed(() => {
    const saved = this.saved();
    const draft = this.draft();
    return !!saved && !!draft && MODULES.some((name) => saved[name] !== draft[name]);
  });

  constructor() {
    inject(Title).setTitle(this.translate.instant('admin.modules.metaTitle'));
    this.load();
  }

  protected load(): void {
    this.status.set('loading');
    this.api.getAdminFeatures().subscribe({
      next: (features) => {
        this.apply(features);
        this.status.set('ready');
      },
      error: () => this.status.set('error'),
    });
  }

  private apply(features: AdminFeatures): void {
    const { availableFromLot, ...flags } = features;
    this.saved.set(flags);
    this.draft.set(flags);
    this.pending.set(availableFromLot);
  }

  /** Lot qui construira le module, ou `null` s'il existe déjà. */
  protected lot(name: ModuleName): number | null {
    return this.pending()[name] ?? null;
  }

  protected enabled(name: ModuleName): boolean {
    return this.draft()?.[name] ?? false;
  }

  /** Confort : on ne propose pas de couper le dernier mode de paiement ; l'API le refuse aussi. */
  protected locked(name: ModuleName): boolean {
    const draft = this.draft();
    if (!draft || (this.lot(name) !== null && !draft[name])) {
      return true;
    }
    return (
      (name === 'paymentSecure' && draft.paymentSecure && !draft.paymentDirect) ||
      (name === 'paymentDirect' && draft.paymentDirect && !draft.paymentSecure)
    );
  }

  protected toggle(name: ModuleName, value: boolean): void {
    this.done.set(false);
    this.draft.update((draft) => (draft ? { ...draft, [name]: value } : draft));
  }

  protected save(): void {
    const draft = this.draft();
    if (!draft || this.sending()) {
      return;
    }
    this.sending.set(true);
    this.failure.set(null);
    this.api.updateFeatures(draft).subscribe({
      next: (features) => {
        this.apply(features);
        this.sending.set(false);
        this.done.set(true);
        this.publicFeatures.load();
      },
      error: (error: unknown) => {
        this.sending.set(false);
        this.failure.set(errorMessage(this.translate, problemCode(error)));
      },
    });
  }
}
