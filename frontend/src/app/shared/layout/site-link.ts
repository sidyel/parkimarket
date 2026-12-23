import { FeatureName } from '../../core/features/features.service';

/** Lien de navigation ; `feature` le masque quand son module est désactivé (9.7). */
export interface SiteLink {
  readonly label: string;
  /** Texte déjà écrit (titre d'une page de contenu) : affiché tel quel, sans traduction. */
  readonly text?: string;
  readonly path: string;
  readonly feature?: FeatureName;
  /** Pas encore de page : le lien reste caché plutôt que de mener à l'accueil. */
  readonly soon?: boolean;
}
