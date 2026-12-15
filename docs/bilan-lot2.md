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
