import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { injectPageStatus } from '../../core/http/page-status';

/**
 * SEO-02 : une seule adresse par contenu. Les adresses `/location/{catégorie}/{ville}` et `/vente/{catégorie}/{ville}`
 * (étape 6.4) renvoient en 301 vers `/location-{catégorie}/{ville}` et `/voiture-a-vendre/{ville}`.
 */
@Component({
  selector: 'pm-moved-landing',
  template: '',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MovedLanding {
  constructor() {
    const route = inject(ActivatedRoute).snapshot;
    const city = route.paramMap.get('ville') ?? '';
    const category = route.paramMap.get('categorie') ?? 'voiture';
    // `moved` place l'en-tête Location et le code 301 au rendu serveur.
    injectPageStatus().moved(
      route.data['type'] === 'vente'
        ? `/voiture-a-vendre/${city}`
        : `/location-${category}/${city}`,
    );
  }
}
