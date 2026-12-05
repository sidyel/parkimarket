import { FeatureName } from '../../core/features/features.service';

/** Lien de navigation ; `feature` le masque quand son module est désactivé (9.7). */
export interface SiteLink {
  readonly label: string;
  readonly path: string;
  readonly feature?: FeatureName;
}
