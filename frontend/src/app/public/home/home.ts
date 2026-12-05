import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { Meta, Title } from '@angular/platform-browser';
import { LucideCircleCheck, LucideCircleMinus } from '@lucide/angular';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { FeatureName, FeaturesService } from '../../core/features/features.service';
import { Badge } from '../../shared/ui/badge/badge';
import { Button } from '../../shared/ui/button/button';

const MODULES: readonly FeatureName[] = [
  'paymentSecure',
  'paymentDirect',
  'subscriptions',
  'promotions',
  'tenders',
  'imports',
];

/** Accueil provisoire du lot 0 ; l'accueil complet (maquette Main) arrive avec le catalogue. */
@Component({
  selector: 'pm-home',
  imports: [Badge, Button, LucideCircleCheck, LucideCircleMinus, TranslatePipe],
  templateUrl: './home.html',
  styleUrl: './home.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Home {
  protected readonly features = inject(FeaturesService);
  protected readonly modules = computed(() =>
    MODULES.map((name) => ({ name, enabled: this.features.isEnabled(name) })),
  );

  constructor() {
    const translate = inject(TranslateService);
    inject(Title).setTitle(translate.instant('home.metaTitle'));
    inject(Meta).updateTag({
      name: 'description',
      content: translate.instant('home.metaDescription'),
    });
  }
}
