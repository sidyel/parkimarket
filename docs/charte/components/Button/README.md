Bouton d'action, en quatre variantes et trois tailles.

## Variantes
- `pm-btn--accent` (terracotta) : **une seule fois par écran**, pour l'action qui fait avancer la transaction : Réserver, Acheter, Payer, Rechercher, Envoyer mon offre.
- `pm-btn--primary` (océan) : actions importantes qui ne sont pas l'action finale : Voir les disponibilités, Publier, Enregistrer.
- `pm-btn--secondary` : action alternative à côté d'un bouton plein (Contacter, Modifier).
- `pm-btn--ghost` : actions discrètes (Annuler, Fermer, Voir plus).

## Tailles
`pm-btn--sm` (36 px, tableaux et barres d'outils), standard (48 px, `control-height`), `pm-btn--lg` (56 px, héros et barre de réservation mobile). `pm-btn--block` prend toute la largeur (mobile, panneaux).

## À fournir
Un libellé qui commence par un verbe, une icône Lucide facultative (avant le texte, ou une flèche après pour « continuer »), et l'état désactivé ou chargement (`disabled` + libellé « … en cours »).

## À éviter
Deux boutons `accent` sur le même écran ; un bouton sans texte (sauf icône seule avec `aria-label`) ; les dégradés et les ombres.
