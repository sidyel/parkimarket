# Bilan du lot 2 – Catalogue (étapes 2.7 à 2.12, faites sans validation intermédiaire)

Consigne du 15/12/2026 : enchaîner sans attendre ; en cas de doute, le choix le plus simple et le plus
prudent, noté ici et dans `questions-ouvertes.md` (« À valider »). Le lot n'est **pas** validé.

## Plans

### 2.7 Annonces et modération (F-PRO-20, F-PRO-21, F-PRO-24, F-ADM-20, RG-04)

Plan validé avant la nuit. Migration V21 : `listings`, `rental_terms`, `sale_terms`, `listing_options`,
`listing_photos` (photos en ligne), `rental_policies`, vue `visible_listings`. Statuts par méthodes du
domaine (9.6). Sans badge, une annonce publiée garde son ancienne version en ligne pendant que titre,
description et photos attendent la décision. Marque, modèle, année, plaque et VIN verrouillés dans ce cas.
API `/owner/listings`, `/admin/listings`, `/public/listings/{id}`, conditions de location par
établissement. Écrans : formulaires courts, « Annonces » dans l'espace, modération dans « À traiter ».

### 2.8 Recherche (F-CLI-11, F-CLI-12, ENF-01)

Migration V22 : vue `listing_search` (une ligne par annonce visible), index, réglage `search.page_size`.
`GET /api/v1/public/listings` : filtres facultatifs, tri, 20 par page. Écran d'après la maquette, adresses
`/location-voiture`, `/location-4x4`, `/voiture-a-vendre`, suivies de la ville et du quartier ; filtres dans
l'adresse. Test à 10 000 annonces exécuté par la CI.

### 2.9 Fiches (F-CLI-14, F-CLI-15)

`GET /public/listings/code/{code}` et `GET /public/parkings/{slug}` ; écrans `/vehicule/...` et
`/etablissement/...`. Aucune donnée privée, 404 si non visible, 301 si l'adresse a changé. Pas de migration :
l'adresse d'un établissement ne change jamais et le code court identifie l'annonce, l'historique d'adresses
prévu est donc inutile.

### 2.10 Accueil (F-CLI-10, SEO-22)

Migration V23 (réglages), `GET /public/home` : dernières annonces, établissements les plus fournis, villes.
Accueil d'après la maquette (un seul bouton terracotta : « Rechercher »). En-tête et pied de page : liens
réels ; un lien sans page reste caché, même si son module est activé.

## Résultats

### 2.7 Annonces et modération — faite

- Fait : annonces de location et de vente (prix seul obligatoire, titre généré modifiable), publication
  directe avec badge, modération sans badge, modification en attente avec ancienne version en ligne,
  suspension et retrait, conditions de location facultatives, modération administrateur, masquage RG-04,
  consultation publique d'une annonce (API seulement, sans plaque ni VIN), montants « FCFA » (UX-10).
- Tests ajoutés : `ListingTest` (cycle de vie 9.6), `ListingIT` (10 cas : F-PRO-20, F-PRO-11, F-ADM-20,
  F-PRO-24, RG-04, RG-14, SEC-03), `fcfa.pipe.spec` (UX-10), parcours Playwright prolongé (publication
  refusée faute de carburant et de boîte, modération, mise en ligne).
- Choix faits sans vous : voir les lignes « À valider » de `questions-ouvertes.md` (remise en ligne sans
  badge remodérée, champs figés, retrait depuis tout statut, véhicule inactif masqué). Les options se
  saisissent dans la partie repliée du formulaire.
- Écarts avec la maquette : aucune maquette pour les écrans de l'établissement et de l'administrateur ;
  ils reprennent les cartes existantes.
- À tester sur téléphone : « Véhicules » → un véhicule → « Mettre en location » ; publier avec une fiche
  incomplète puis compléter ; saisie d'une option (trois champs côte à côte) ; modération puis
  modification d'une annonce en ligne côté administrateur.

### 2.8 Recherche — faite

- Fait : recherche publique avec tous les filtres de F-CLI-11 sauf les dates, tri par date et par prix,
  pagination, squelettes, état vide, rendu côté serveur.
- Tests ajoutés : `SearchIT` (type d'offre, chaque filtre, tri, pages, RG-04), `SearchPerformanceIT`
  (10 000 annonces, 95e centile sous 1 s), `search-url.spec`, étape « un visiteur trouve l'annonce » dans
  le parcours.
- Choix faits sans vous : champ « Mot-clé » sur le titre ; « 7 places et plus » en raccourci ; la recherche
  porte sur la ville de l'établissement.
- Écarts avec la maquette : pas de dates ni de prix total (lot 3) ; pas de note, d'avis, d'annulation, de
  distance ni de paiement (lots 3 et 4) ; pas de « Publier mon besoin » (lot 6) ; pas de « Livraison à
  domicile » ; tri « Plus récents » au lieu de « Recommandés ».
- À tester sur téléphone : ouvrir « Filtres », combiner plusieurs filtres, le bouton retour du navigateur,
  les raccourcis, l'adresse partagée à quelqu'un d'autre.

### Corrections faites en route

- CI : le job des parcours était arrêté (code 143) depuis la 2.7, faute de mémoire sur l'exécuteur.
  Mémoire des JVM bornée et suivie dans `ci.yml`.
- Fiche véhicule : une saisie faite avant la fin du chargement était écrasée ; le formulaire attend.
- Parcours : la limite de requêtes (SEC-04) est désactivée dans leur environnement seulement. À noter :
  100 requêtes par minute et par adresse, c'est peu pour un établissement qui travaille vite, surtout
  derrière une adresse partagée d'opérateur mobile. Réglage `security.requests.max_per_minute`, à revoir.
- Routes de l'espace et de l'administration chargées à la demande (budget du paquet initial).

### 2.9 Fiches — faite

- Fait : fiche annonce (galerie, repères, caractéristiques, équipements, conditions, prix détaillés,
  établissement), barre de prix collée en bas sur téléphone, page établissement (bannière, logo, horaires,
  services, photos, annonces à louer et à vendre), 404 et 301.
- Tests ajoutés : `PublicPagesIT` (contenu, absence de plaque, téléphone et NINEA, RG-04) ; parcours
  prolongé (fiche, établissement, 301, 404).
- Choix faits sans vous : badge « Documents vérifiés » affiché sur la fiche ; adresse de l'établissement
  affichée quand elle est renseignée ; les annonces d'un établissement sont chargées 20 par 20.
- Écarts avec la maquette : pas de réservation, de paiement, de dates ni de bouton « Contacter » (lots 3
  et 4) ; pas de note ni d'avis ; pas de calendrier ni de carte ; « Répond en moins d'une heure » absent ;
  galerie à faire défiler au lieu de la mosaïque ; la barre du bas n'a pas de bouton « Réserver ».
- À tester sur téléphone : faire défiler les photos au doigt, la barre de prix en bas, les liens vers
  l'établissement, les horaires.

- Budget du paquet initial : seuil d'avertissement relevé de 550 à 600 Ko (brut). Le poids transféré est
  de 136 Ko, sous les 250 Ko de UX-23 ; à surveiller à la clôture (2.12).
- CI de la 2.8 : verte sur les quatre jobs (parcours compris).

### 2.10 Accueil — faite

- Fait : accueil (présentation, recherche par type et ville, engagements, dernières annonces, catégories,
  établissements populaires, appel aux établissements, liens vers les villes), liens réels dans l'en-tête et
  le pied de page, « Publier mon véhicule » mène à la demande d'établissement.
- Tests ajoutés : `HomeIT`, `home.spec`, `layout.spec` (aucun lien sans page), étape de l'accueil dans le
  parcours.
- Choix faits sans vous : « à la une » = les plus récentes tant que les mises en avant sont désactivées ;
  « populaires » = les plus d'annonces (pas d'avis) ; pied de page réduit à 3 liens (le reste n'a pas de
  page) ; nombres d'éléments dans les réglages `home.*`.
- Écarts avec la maquette : pas de dates dans la recherche, pas de note sur les cartes, pas de bloc
  « appels d'offres », ni « à importer », ni « avec chauffeur » dans les catégories ; l'illustration est
  dessinée avec les couleurs de la charte.
- À tester sur téléphone : la barre de recherche, le choix de ville, le défilement des cartes.
- CI : la compilation du rendu serveur dépassait la mémoire de l'exécuteur (7,7 Go) ; mémoire de Node
  plafonnée à 3 Go et plus gros processus tracés dans le journal.

### 2.11 Référencement (SEO-01 à 05, 07 à 09, MKT-13) — faite

- Plan : migration V24 (adresse du site et modèles de titres et descriptions dans les réglages, SEO-03),
  `GET /public/seo` et `PUT /admin/seo` (audité), `sitemap.xml` et `robots.txt` calculés par l'API et servis
  à la racine par le site, service Angular `Seo` appliqué à l'accueil, la recherche, la fiche et
  l'établissement : titre, description, canonique, `robots`, Open Graph, `fr-SN`, JSON-LD (`Organization`,
  `WebSite`, `BreadcrumbList`, `Car` + `Offer`, `AutoRental`/`AutoDealer`/`ParkingFacility`), fil d'Ariane
  visible (SEO-08), écran admin « Référencement ».
- Fait : tout ce qui précède. Les filtres et tris sont en `noindex, follow` ; la pagination reste indexable
  (`?page=N`) ; une recherche vide est en `noindex`. Les ancres des photos disent « titre à louer à ville ».
- Tests ajoutés : `SeoIT` (plan du site, robots, modèles lisibles et protégés), `seo.spec`, `home.spec`
  (titre issu du modèle, canonique), parcours : HTML rendu par le serveur (canonique, `robots`, Open Graph,
  `Car`, `BreadcrumbList`, `fr-SN`, noindex d'un tri, `robots.txt`, `sitemap.xml`).
- Choix faits sans vous : modèles à variables ({titre}, {ville}, {prix}, {lieu}…) ; adresse du site à régler
  en production dans l'écran Référencement ; pas d'« image de partage générée » : la première photo de
  l'annonce sert (à reprendre au lot 6 avec les polices dans Docker) ; pas de numéro de vue dans le texte
  alternatif (« vue avant ») car les photos n'ont pas de vue enregistrée : « photo N » ; pas de pages
  ville × catégorie indexées avant le lot 6 (SEO-20), les filtres restent en `noindex`.
- Écarts avec la maquette : aucun écran nouveau côté public hormis le fil d'Ariane.
- À tester à la main : saisir l'adresse du site dans l'écran Référencement ; partager une fiche sur
  WhatsApp et Facebook (aperçu) ; ouvrir `/sitemap.xml` et `/robots.txt` ; outil de test des résultats
  enrichis de Google une fois en ligne.
- CI : les parcours servent désormais le site compilé (`e2e/support/serve-ssr.mjs`) au lieu de `ng serve`,
  qui dépassait la mémoire de l'exécuteur ; ils sont aussi deux fois plus rapides.

### 2.12 Clôture du lot 2

- Critère « Terminé quand » : **« Un parking validé publie un véhicule, visible et trouvable par un visiteur »**.
  Rempli : le parcours `lot2.e2e.ts` (vert en local et en CI) fait demander un établissement par un client, le
  fait valider par l'administrateur, publier un véhicule avec ses photos et son annonce, la fait modérer, puis un
  visiteur sans compte la trouve sur l'accueil, par la recherche (ville, filtres), sur sa fiche et sur la page de
  l'établissement ; l'adresse ancienne répond 301, l'inconnue 404, et un robot lit le HTML complet.
- Mesure Lighthouse (téléphone, 4G simulée, site compilé avec compression comme Nginx, données des parcours) :

  | Page | Performance | Accessibilité | Bonnes pratiques | SEO | LCP | CLS |
  | --- | --- | --- | --- | --- | --- | --- |
  | Accueil | 80 | 100 | 100 | 100 | 2,8 s | 0 |
  | Recherche | 73 | 100 | 100 | 100 | 2,4 s | 0 |
  | Fiche | 81 | 100 | 100 | 100 | 2,3 s | 0 |

  UX-20 : la recherche et la fiche tiennent le LCP de 2,5 s, **l'accueil non (2,8 s)** ; CLS à 0 partout.
  UX-23 : 136,8 Ko de JavaScript initial compressés pour 250 Ko permis. Rien d'évident à gagner sans
  autoriser un chargement différé de l'accueil ; à reprendre au lot 6 (polices hébergées par nous,
  styles critiques). L'INP n'est pas mesuré ici (données réelles à suivre).
- Accessibilité (ENF-06) : score Lighthouse 100 sur les trois pages ; le contrôle au clavier et sur un lecteur
  d'écran reste à faire à la main.
- Corrections de la clôture : feuille de polices Google chargée sans bloquer l'affichage ; parcours servis sur
  le site compilé (mémoire de la CI) ; `ng serve` n'est plus utilisé par les parcours.
- À tester à la main sur téléphone : accueil, recherche avec filtres (panneau), fiche (galerie au doigt),
  page établissement, partage d'une fiche sur WhatsApp ; réglage de l'écran « Référencement » de l'administrateur ;
  ouvrir `/sitemap.xml` et `/robots.txt`.
- Le lot n'est pas marqué comme validé : c'est à vous de le faire après vos vérifications.
