ParkiMarket est la place de marché des véhicules au Sénégal : location, vente, import et places de parking, proposés par des établissements vérifiés. L'interface doit inspirer **confiance** (on y confie de l'argent et une voiture), rester **chaleureuse et locale** (Dakar, la lumière, l'océan) et paraître **premium sans être froide**. Le style s'appelle « Dakar moderne ».

## Principes

1. **La confiance d'abord.** Prix final affiché dès la carte, établissement et note visibles, badge « vérifié », phrase de réassurance à chaque paiement.
2. **Une seule action forte par écran.** `terracotta` est réservé au bouton qui fait avancer la transaction. Tout le reste est `ocean`, contour ou fantôme.
3. **De la lumière, pas des effets.** Fonds ivoire (`surface`), photos lumineuses, ombres légères. Aucun dégradé, aucun effet de verre, aucun néon.
4. **Le local, avec retenue.** L'arche, l'horizon océan et le soleil ocre sont nos signes. On ne plaque pas de motifs « africains » génériques.
5. **Rapide sur un téléphone en 3G.** Mobile d'abord, images légères, une colonne claire.

## Ton et rédaction

- Vouvoiement, phrases courtes, mots simples. On parle de « paiement sécurisé », jamais de « séquestre » côté client.
- Les boutons commencent par un verbe : « Réserver ce véhicule », « Voir les disponibilités », « Publier mon besoin », « Envoyer mon offre ».
- Chiffres à la française : « 25 000 FCFA », « 4,8 », « ven. 12 déc., 9 h », avec des espaces insécables dans les montants pour qu'ils ne se coupent jamais. Toujours l'unité : « / jour », « estimé rendu Dakar ».
- Pas d'emoji dans l'interface, pas de points d'exclamation en série, pas de majuscules à chaque mot.
- Messages d'erreur qui disent quoi faire : « Ce véhicule n'est plus libre à ces dates. Choisissez d'autres dates ou un véhicule proche. »
- Exemples de titres : « Louez un véhicule à Dakar, payez en toute sécurité », « Votre parking, vos véhicules, vos revenus ».

## Couleurs

- Fond de page `surface` (ivoire). Cartes, panneaux et champs en `surface-raised`. Bandes de section alternées en `surface-sand`.
- Texte `ink` ; texte secondaire `ink-muted` (jamais plus clair). Sur `night`, texte `night-ink` et `night-muted`.
- `ocean` est la couleur de marque : boutons principaux, liens, onglet actif, focus, logo.
- `terracotta` : uniquement le bouton d'action finale (Réserver, Acheter, Payer, Rechercher). Texte posé sur `terracotta-soft` en `terracotta-strong`.
- `sun` (ocre) : étoiles, badge « À la une », trait d'horizon. Texte posé dessus toujours en `ink`.
- États : `success` (vert baobab), `warning`, `danger`, chacun avec son fond `*-soft` et toujours avec un mot ou une icône, jamais la couleur seule.
- `night` pour le pied de page, le bandeau sombre de l'accueil et la barre latérale de l'admin.
- Répartition indicative d'un écran : 70 % ivoire et blanc, 20 % photos, 8 % océan, 2 % terracotta et ocre.

## Typographie

- Deux familles Google Fonts : **Syne** (titres, `font-display`) et **Figtree** (tout le reste, `font-sans`). Ne pas utiliser Inter, Roboto ni Poppins.
- Titres : `display-xl` (accueil seulement), `display-l` (pages d'atterrissage), `heading-1` (titre de page), `heading-2` (section). Syne seulement en 24 px et plus.
- Texte : `heading-3` (titre de carte), `body-l` (chapeau), `body` (courant), `small` (méta), `label` (libellés, onglets).
- Prix : `price`, chiffres tabulaires (`font-variant-numeric: tabular-nums`).
- Un titre de section peut porter le trait d'horizon (classe `pm-horizon`) : 48 × 4 px en `sun`. Une fois par section, pas plus.

## Espacement et grille

- Échelle : `space-1` 4 · `space-2` 8 · `space-3` 12 · `space-4` 16 · `space-6` 24 · `space-8` 32 · `space-12` 48 · `space-16` 64.
- Contenu limité à `container-max` (1200 px), grille de 12 colonnes, gouttière `space-6`. Marges latérales `space-4` sur mobile.
- Entre sections : `space-16` sur ordinateur, `space-12` sur mobile.
- Contrôles à `control-height` (48 px) : cible tactile confortable.

## Formes, ombres et mouvement

- Rayons : `radius-sm` (champs, petits boutons), `radius-md` (boutons, choix), `radius-lg` (cartes, photos, panneaux), `radius-pill` (badges, onglets).
- **L'arche** est la forme signature : cadre photo dont le haut est un arc complet (classe `pm-arch`). On l'utilise pour le visuel du héros et la photo d'un établissement, jamais pour les cartes de résultats.
- Ombres : `shadow-card` au survol d'une carte et sur le panneau de réservation, `shadow-pop` pour la recherche posée sur une photo, les menus et les fenêtres. Rien d'autre.
- Mouvement : 150 à 200 ms, `ease-out`, sur la couleur et l'ombre. Pas de rebond, pas de parallaxe, rien qui bouge tout seul. Respecter `prefers-reduced-motion`.

## Photos et images

- Vraies photos de véhicules, en lumière naturelle, de préférence au Sénégal (rue, corniche, parking). Pas d'images générées par IA, pas de photos de banque d'images à fond blanc pour le héros.
- Cartes : format 4:3, photo principale de trois quarts avant. Fiche : galerie 16:9 puis vignettes.
- Guide pour les établissements (affiché au dépôt des photos) : véhicule propre, de jour, trois quarts avant, intérieur, compteur, coffre ; pas de texte ni de numéro de téléphone sur les photos.
- En attendant une photo : fond `surface-sunk` avec la silhouette du véhicule, jamais une icône grise générique.

## Iconographie

- Jeu d'icônes **Lucide** (contour, trait 1,75, 20 px ; 16 px dans le texte méta ; 14 px dans les badges), couleur héritée du texte. Paquet `lucide-angular` dans l'application.
- Toujours une icône + un mot pour les états et les caractéristiques. Une icône seule doit avoir un `aria-label`.
- Pas d'emoji, pas d'illustrations 3D.
- Il n'y a pas encore de logo : le nom s'écrit « ParkiMarket » en Syne 800, couleur `ocean`.

## Composants

| Composant | Rôle |
| --- | --- |
| Button | Actions : `accent` une fois par écran, `primary`, `secondary`, `ghost` |
| Field | Champs avec libellé, aide, erreur, suffixe FCFA |
| Badge | Confiance, import, mise en avant, états |
| SearchBar | Recherche à onglets de l'accueil |
| VehicleCard | Carte véhicule (location, vente, import) |
| PaymentChoice | Choix paiement sécurisé ou direct |
| PriceSummary | Récapitulatif et bouton de paiement |
| StatCard | Indicateurs de l'espace établissement et admin |

Les classes CSS sont dans `components/bundle.css`, préfixe `pm-`. Dans Angular, chaque composant devient un composant standalone qui applique ces classes ; PrimeNG est thématisé avec les mêmes tokens (`ocean` en couleur primaire, rayons et polices de cette charte).

## Accessibilité

- Contraste du texte d'au moins 4,5:1 (vérifié pour toutes les paires ci-dessus), 3:1 pour les bordures de contrôles (`line-strong`) et le focus.
- Anneau de focus `focus` de 2 px, décalé de 2 px, sur tout élément interactif.
- Libellés visibles sur tous les champs ; erreurs reliées au champ (`aria-describedby`).
- Taille de texte minimale 13 px ; pas de texte dans les images.

## À ne jamais faire

- Dégradés bleu-violet, effets de verre, néon, ombres lourdes.
- Cartes avec une bordure colorée à gauche, emoji décoratifs, chiffres de façade (« +10 000 clients satisfaits » sans données).
- Plus d'un bouton `terracotta` par écran ; du texte blanc sur `sun`.
- Polices génériques (Inter, Roboto, Poppins, Montserrat).
