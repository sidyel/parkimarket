# Lot 4 – Vente et social : plan, décisions et état

Ligne du lot (16.1) : essais, offres, réservations d'achat, conclusion de vente, avis, messagerie, favoris, carte,
signalements, gestionnaires. Fonctionnalités : F-CLI-13, 16, 30 à 35, 51 à 53 ; F-PRO-04, 22, 40 à 43 ; F-ADM-21, 22.
Terminé quand : une vente complète avec acompte, et une autre en espèces, aboutissent avec la bonne commission.

Le lot 4 avance en 12 étapes, avec un arrêt après chacune. Chaque étape finit par ses tests, la CI verte, un commit et
la mise à jour de `docs/avancement.md`. Le lot 4 a été mis en pause pendant que le lot 3 se terminait (3.15 à 3.18) ;
il a repris à la 4.2.

## Plan (4.1 à 4.12)

| Étape | Contenu | Prouvé par |
| --- | --- | --- |
| **4.1** Gestionnaires | Invitation par téléphone, rattachement, désactivation à effet immédiat. L'accès passe de « propriétaire » à « propriétaire ou gestionnaire actif » ; finances et paramètres restent au propriétaire (F-PRO-04, 2.1) | Matrice SEC-03 sur chaque route `/owner` : propriétaire, gestionnaire, gestionnaire d'un autre établissement, désactivé, client. Un test échoue si une nouvelle route n'y figure pas |
| **4.2** Messagerie | Conversation liée à une annonce ou une réservation, pièces jointes privées, non-lus, SMS après 1 h une seule fois par série de messages (F-CLI-30, F-CLI-52, SEC-09, 13.2) | XSS, pièce jointe d'autrui refusée, SMS avec `Clock` |
| **4.3** Essais et offres | Demande d'essai, autre date ; offre si l'annonce est négociable, contre-offre, acceptation ou refus (F-CLI-31, F-CLI-32, F-PRO-40) | Transitions, annonce non négociable, e2e |
| **4.4** Blocage d'achat | Cycle 9.6, avec ou sans acompte en ligne, 72 h réglables (7 jours max), rappel à 12 h, expiration (F-CLI-33, F-PRO-41, RG-30, RG-31) | Deux clients en même temps : un seul blocage, garanti en base. Paiement arrivé après expiration |
| **4.5** Conclusion | Prix final, solde en ligne ou direct, commission plafonnée, `VENDU`, annonces fermées, locations futures annulées et remboursées, avertissement avant de conclure. Ferme le `VENDU` manuel (F-CLI-34, F-PRO-42, RG-32, RG-33) | Sous le plafond, au plafond, au-dessus ; acompte inférieur à la commission ; location en cours |
| **4.6** Fonds, bon de vente, mes achats | Remise déclarée, « J'ai reçu les clés » ou « Je conteste » (bloque les fonds, alerte admin), libération à 72 h. La libération du lot 3, écrite pour la location, devient commune. Bon de vente en PDF avec OpenPDF, et « Mes achats » (F-CLI-35, 8.7) | Confirmation, silence 72 h, contestation ; tests du lot 3 inchangés |
| **4.7** Cas croisés et fraude | Location et vente sur un même véhicule, vente hors plateforme, deux alertes dans « À traiter » (F-PRO-22, F-PRO-43, 8.5) | Bornes : -20 % exactement ne signale pas, au-delà oui |
| **4.8** Avis | Dépôt après location ou vente terminée, réponse, masquage admin, note recalculée, **avis récents du tableau de bord (F-PRO-60, reporté du lot 3)** (F-CLI-51, F-ADM-21, RG-40, RG-41) | 30 jours, 48 h, avis masqué exclu de la moyenne |
| **4.9** Signalements et favoris | Signalement et son traitement, favoris, `add_to_wishlist` et `generate_lead` (F-CLI-53, F-ADM-22, F-CLI-16, MKT-02, MKT-11) | Appartenance, `event_id` commun Pixel et API |
| **4.10** Carte | Position choisie en touchant la carte (y compris pour les établissements déjà validés), « autour de moi », tri par distance (F-CLI-13, F-CLI-12) | SSR sans Leaflet, géolocalisation refusée, établissement sans position |
| **4.11** Visibilité | « Vendu » et « Plus disponible » 90 jours puis 410, flux Meta, WhatsApp, aide Google Business Profile (SEO-06, MKT-12, MKT-14, SEO-23) | Codes HTTP au jour 89 et au jour 91, aucun numéro dans le HTML public ni le flux |
| **4.12** Clôture | Les deux ventes de bout en bout en Playwright, tableau de clôture du lot (CLAUDE.md, point 6), bilan | Voir ci-dessous |

Les deux ventes de référence de la 4.12, au taux initial de 3 % plafonné à 500 000 FCFA (lu en base, jamais dans le code) :

- **Avec acompte en ligne** : 8 000 000, dont 500 000 en ligne. Commission 240 000, retenue sur l'acompte ;
  260 000 à reverser à l'établissement ; 7 500 000 payés en direct.
- **En direct, sans acompte** : 20 000 000. 3 % ferait 600 000, donc **commission due 500 000**. Ce cas prouve aussi
  le plafond.

### Ce qui est obligatoire (tout le reste est facultatif)

| Écran | Obligatoire | Justification |
| --- | --- | --- |
| Inviter un gestionnaire | Téléphone, au moins un établissement | F-PRO-04 |
| Envoyer un message | Un texte ou une pièce jointe | F-CLI-52 |
| Demander un essai | Date et heure | F-CLI-31 |
| Offre, contre-offre | Montant | F-CLI-32 |
| Bloquer un véhicule | Mode de paiement ; accepter les conditions de l'acompte, s'il y en a un | F-CLI-33, RG-31 |
| Conclure | Prix final, prérempli avec l'offre acceptée ou le prix affiché | RG-33 |
| Déclarer la remise | Une case « clés et documents remis » | F-PRO-42 |
| Contester la remise | Un motif court | 8.7, l'admin doit pouvoir décider |
| Avis | La note ; commentaire facultatif | F-CLI-51 |
| Masquer un avis | Motif | F-ADM-21 |
| Signaler | Un motif dans une liste ; détails facultatifs | F-CLI-53 |
| Traiter un signalement | Une décision et une note | F-ADM-22, journal d'audit |
| Vente hors plateforme | Une confirmation, aucun champ | F-PRO-43 |
| Position GPS, favoris | Rien | — |

## Décisions validées

Toutes sont aussi dans `docs/questions-ouvertes.md`.

| Sujet | Décision | Date |
| --- | --- | --- |
| WhatsApp (MKT-14, 4.11) | **Option C** : « Contacter sur WhatsApp » seulement après un essai confirmé par l'établissement, un achat bloqué ou une location confirmée. La messagerie passe d'abord ; le numéro n'est servi par l'API qu'à ce client-là. « Partager sur WhatsApp » reste ouvert à tous, il ne révèle rien | 16/12/2026 |
| Carte (F-CLI-13, 4.10) | **Geoapify** : tuiles raster dans Leaflet. URL, clé et attribution dans les réglages ; clé restreinte au domaine (elle est visible dans le navigateur). **À relire avant la mise en production : les conditions d'usage commercial de l'offre choisie** | 16/12/2026 |
| Acompte conservé (RG-31, 4.4 et 4.5) | Le désistement est déclaré par le client ou par l'établissement ; le client a 48 h (réglable) pour contester, avec alerte admin en cas de contestation. Sans déclaration à l'expiration : remboursement. La commission de vente s'applique à l'acompte conservé | 16/12/2026 |
| Location payée en direct, puis vente conclue (RG-32, 4.5) | Ne pas bloquer la vente. La location est annulée, le montant à rendre est indiqué à l'établissement, le client est prévenu et une alerte « À traiter » s'ouvre. Le client reçoit « Avez-vous été remboursé de X FCFA ? » ; « Non » crée une alerte, comme pour les espèces | 16/12/2026 |
| Acceptation des invitations (F-PRO-04, 4.1) | Une personne qui a déjà un compte reçoit une notification (application et SMS) avec « Accepter » ou « Refuser ». Elle n'est rattachée qu'après avoir accepté. L'invitation en attente apparaît dans « Équipe ». Sans compte : SMS avec le lien d'inscription, l'invitation s'applique à la création du compte | 16/12/2026 |
| Reçus et bon de vente (4.6) | **OpenPDF**, déjà en place depuis la 3.18 (`common/pdf/PdfSheet`, `ReceiptService`) : le bon de vente le réutilise, rien à ajouter | 17/12/2026 |

## État

### 4.1 Gestionnaires : faite et validée (16/12/2026)

- Commits : `555ed42` (gestionnaires, 2.1, SEC-03, SEC-04) et `774fe9c` (invitation à accepter ou refuser,
  notifications 13.2 et vérification du lot 3).
- Fait : invitation par téléphone (un SMS peut couvrir plusieurs établissements), rattachement automatique au numéro
  prouvé, retrait à effet immédiat avec le même jeton, finances et paramètres réservés au propriétaire, invitation
  en attente visible dans « Équipe ».
- Preuves : `ParkingManagerIT` (`f_pro04_*`, `sec03_*`, `sec04_*`, `r8_4_cashRecordedByAManager*`,
  `r13_2_managersAreToldWhenAClientCancels`), `OwnerRoutesAccessIT` (une ligne par route `/api/v1/owner/**`, un test
  échoue si une route manque), `lot4.e2e.ts` (deux parcours : compte existant puis acceptation ; invitation par SMS,
  inscription, retrait de l'accès).

### 4.2 Messagerie : faite (17/12/2026), en attente de validation

- Migration `V43__messaging.sql` : `conversations` (une par client et établissement), `messages` (contexte
  `listing_id`, `reservation_id`, pièce jointe privée, `read_at`), réglages `messaging.*`.
- Backend `sn.parkimarket.messaging` : `MessagingService`, `ContactMasking`, `ContactUnlockSource`
  (implémentée par `RentalContactUnlock` : location confirmée ; essai 4.3 et achat 4.4 s'y inscriront), `MessagingSmsJob`.
  Routes : `/api/v1/me/conversations…` (client) et `/api/v1/owner/parkings/{parkingId}/conversations…` (propriétaire et
  gestionnaires, une ligne par route dans `OwnerRoutesAccessIT`).
- Écrans : `pm-messages-view` partagé (client `/mes-messages`, établissement `/espace/messages`), « Contacter » sur la
  fiche annonce, sur le détail d'une réservation, « Écrire au client » sur les réservations de l'établissement.
- Preuves : `MessagingIT` (XSS, pièce jointe d'autrui refusée, gestionnaire retiré, masquage avant et après location
  confirmée, SMS à 59 puis 61 minutes, une fois par série, préférences SMS, limite d'envoi), `ContactMaskingTest`
  (formats +221, 77, 78, 76, 70, 75 avec ou sans espaces, internationaux, e-mails, montants et dates épargnés),
  `OwnerRoutesAccessIT`, `messages-view.spec.ts`, parcours `lot4.e2e.ts` (« Messagerie »).
- Limites connues : pas de pastille de non-lus dans l'en-tête (le centre de notifications alerte déjà ; non-lus affichés
  dans la liste) ; un numéro écrit dans une pièce jointe n'est pas masqué.

### 4.3 à 4.6 Essais, offres, blocage, conclusion, fonds : plan appliqué sans attente (18/12/2026)

Les quatre étapes partagent le module `sale`, la même migration de données et les mêmes écrans (« Mes achats »,
« Ventes »). Elles sont livrées dans **un seul commit** (voir « Écart » plus bas).

**Plan**

- Migrations : `V44__test_drives_and_offers.sql` (essais, offres, réglages `sales.offer_expiry_hours`,
  `sales.accepted_offer_hours`) ; `V45__purchase_holds.sql` (`purchase_holds`, index unique « un seul blocage actif par
  véhicule », `listings.suspended_for_purchase`, `parkings.purchase_hold_hours`, réglages `sales.hold_*`,
  `sales.handover_release_hours`, `sales.desist_contest_hours`, `sales.client_confirmation_hours`,
  `sales.price_alert_percent`).
- Domaine : `TestDrive`, `PriceOffer`, `PurchaseHold` (toutes les transitions par méthodes qui refusent les autres).
- Services : `TestDriveService`, `OfferService`, `PurchaseService`, `SaleFunds`, `PurchasePayments` (port de paiement
  `VENTE`), effets sur les annonces (`SaleListingEffects`) et les locations (`SaleRentalEffects`), tâche planifiée `SaleJobs`.
- Routes client `/api/v1/me/test-drives`, `/offers`, `/purchases` ; établissement
  `/api/v1/owner/parkings/{id}/test-drives`, `/offers`, `/purchases`, `/purchase-hold`.
- Écrans : voir « Écrans » dans l'état de chaque étape.

**Champs et étapes obligatoires** (règle de simplicité)

- Essai : annonce et date future (sans date il n'y a rien à confirmer).
- Offre : montant strictement inférieur au prix affiché, annonce négociable (RG de F-CLI-32).
- Blocage : acceptation des conditions **seulement s'il y a un acompte** (RG-31 : l'acompte peut être conservé).
- Conclusion : rien d'obligatoire (prix final prérempli, mode du solde = direct par défaut) ; confirmation de
  l'annulation des locations futures seulement s'il y en a (RG-32).
- Désistement déclaré par l'établissement : motif facultatif.

**Choix pris sans l'utilisateur : validés par l'utilisateur le 18/12/2026 (4.3 à 4.11), sauf le choix 3, modifié**

1. Acompte non payé en ligne parce que le paiement sécurisé est désactivé : le blocage commence tout de suite et
   l'acompte se règle au parking (rien n'est enregistré côté plateforme).
2. Durée du blocage : réglage de l'établissement sinon `sales.hold_hours` (72 h), plafonnée à `sales.hold_max_hours`
   (168 h).
3. **Modifié par l'utilisateur (18/12/2026)** : un acompte payé après l'expiration du délai de paiement rétablit le
   blocage si aucun autre client n'a bloqué le véhicule entre-temps ; sinon il est remboursé (`PurchaseIT.rg30_*`, un test
   par cas).
4. Désistement du client : acompte conservé sur-le-champ ; la commission de vente (taux figé, plafond RG-33) est
   prélevée sur l'acompte conservé, le reste est à reverser.
5. Désistement déclaré par l'établissement : le client a 48 h pour contester (`sales.desist_contest_hours`) ; une
   contestation ouvre l'alerte `PURCHASE_DESIST_CONTESTED` et garde l'acompte bloqué ; sans contestation, l'acompte est
   conservé. Sans déclaration à l'expiration du blocage, l'acompte est remboursé.
6. Conclusion : le véhicule passe à « vendu » et toutes ses annonces sont archivées dès la conclusion (RG-32), pas à la
   remise. La remise reste suivie sur l'achat.
7. Solde direct : l'établissement clique « Solde reçu », le client répond à « Avez-vous bien payé ? » (8.4) ; sans
   réponse en 72 h (`sales.client_confirmation_hours`) c'est considéré comme confirmé.
8. Libération des fonds : « J'ai reçu les clés », ou 72 h après « Véhicule remis » sans contestation ; une contestation
   garde les fonds et ouvre l'alerte `PURCHASE_DISPUTED` (la décision de l'administrateur reste à construire : voir
   questions ouvertes).
9. Une location en cours bloque « Véhicule remis » (F-PRO-22) ; les locations futures confirmées sont annulées avec
   remboursement à 100 % de ce qui a été payé en ligne, et une alerte `SALE_CASH_TO_RETURN` signale ce qui a été payé en
   direct et que l'établissement doit rendre.
10. Prix du blocage : l'offre acceptée encore valable (72 h), sinon le prix affiché.

**Écart** : les quatre étapes sont dans un seul commit (4.3 à 4.6), car elles partagent le module, la migration `V45` et
les écrans ; l'arrêt « une étape, un commit » n'a pas été tenu.

**Tests existants modifiés (à relire)** : `VehicleTest` et `VehicleIT.rg03` supposaient que « vendu » se règle à la main ;
ils vérifient maintenant que c'est refusé (409) et passent par `Vehicle.sell()` ou la base (décision « VENDU n'est plus
réglable à la main », RG-32). Aucun test supprimé ni désactivé ; aucun montant attendu modifié. `lot1.e2e.ts` : délai
d'attente de la page de vérification porté à 60 s, car l'envoi du courriel d'inscription prend environ 15 s sur ce poste
(mesuré à 14,6 s avec l'API seule) ; sans lien avec le lot 4.

**Preuves backend** : `SaleIT` (13), `PurchaseIT` (23 tests propres : ventes de référence (a) et (b), RG-30 à RG-33,
désistements, contestation, libération au délai, solde en ligne, locations croisées, alerte de prix à 20 % exactement et
juste en dessous), `OwnerRoutesAccessIT` (routes `/purchases`, `/test-drives`, `/offers`, `/purchase-hold`). `./mvnw verify` : 484 tests,
0 échec. `PurchaseIT` hérite de `SaleIT`, qui est donc exécuté deux fois (durée du verify : environ 45 min).

**Preuves écrans** : `npm test` 141, lint, build ; e2e « Vente » : vente (a) 8 000 000 FCFA avec acompte de 500 000 payé
en ligne (240 000 retenus, 260 000 à reverser, 7 500 000 payés en direct) et vente (b) 20 000 000 FCFA en direct
(commission due 500 000). Tout `npm run e2e` : 15 tests verts après l'ajustement de `lot1`.

**Écrans** : `/acheter/:code` (bloquer, demander un essai, proposer un prix), `/mes-achats` (achats, offres, essais),
`/espace/ventes` (conclure, solde reçu, remis, désistement, contre-offre, durée du blocage).

**À tester à la main** : le blocage avec acompte (parcours de paiement de test), la conclusion avec location à venir
(avertissement puis annulation), « Je conteste » après la remise, la contestation d'un désistement, le rappel 12 h avant
la fin du blocage (tâche planifiée), les SMS reçus à chaque étape.

**Limites connues** : pas d'écran administrateur pour trancher une contestation de remise ou de désistement (l'alerte
est ouverte, la décision d'argent reste à faire côté admin) ; pas de bon de vente PDF ni de « Mes achats » avec reçu
(4.6, voir « À faire ») ; `PaymentLedger` n'affiche pas encore les paiements de vente dans « Mes paiements » ;
F-PRO-43 (vente hors plateforme) reste à faire.

### Étapes 4.3 à 4.12 : faites (voir ci-dessous), complétées par la 4.13

## 4.7 à 4.9 : cas croisés, avis, signalements, favoris, pastille (18/12/2026)

### 4.7 Cas croisés et fraude : partiel

| Règle | État | Preuve |
| --- | --- | --- |
| Une location en cours bloque la remise du véhicule vendu | Fait (en 4.6) | `PurchaseIT` (locations croisées) |
| Alerte de prix si le prix final est à plus de 20 % sous le prix affiché, exactement 20 % sans alerte (seuil `sales.price_alert_percent`) | Fait (en 4.6) | `PurchaseIT` (alerte à 20 %) |
| Alerte si une vente hors plateforme (F-PRO-43) suit un essai ou une offre d'un client de la plateforme | **Absent** : F-PRO-43 n'existe pas encore, il n'y a donc rien à croiser | aucune |

### 4.8 Avis (F-CLI-51, F-PRO-60, F-ADM-21, RG-40, RG-41)

- **Fait** : migration `V46__reviews.sql` (table `reviews`, un avis par auteur et par transaction, réglages
  `reviews.deadline_days` 30, `reviews.edit_hours` 48, `reviews.max_length` 1000) ; `ReviewService` ; avis après une
  location `TERMINEE` ou une vente `CONCLUE`, dans les 30 jours, modifiable 48 h ; réponse de l'établissement
  (propriétaire et gestionnaires) ; masquage par l'administrateur avec motif, et rétablissement ; moyenne et nombre
  calculés sans les avis masqués ; `AggregateRating` dans le JSON-LD de la page de l'établissement seulement s'il y a au
  moins un avis (SEO).
- **Écrans** : formulaire `pm-review-form` (réservation terminée, achat conclu), page publique de l'établissement,
  `/espace/avis` (réponse), `/admin/avis` (masquer, rétablir).
- **Champ obligatoire** : la note (1 à 5), exigée par RG-40. Le commentaire est facultatif.
- **Preuves** : `ReviewIT` (6 tests : éligibilité, délai, modification 48 h, réponse, masquage et moyenne, accès) ; e2e
  `Vente` (avis 4/5, JSON-LD `AggregateRating`, réponse de l'établissement).
- **Partiel** : les « avis récents » ne sont pas dans le tableau de bord F-PRO-60 ; l'établissement les voit sur sa page
  `/espace/avis` (le dernier en premier). Validé ; en plus, les trois derniers avis sont au tableau de bord (4.13).
- **Validé** : un avis masqué reste visible de son auteur et de l'établissement, avec la mention « masqué ».

### 4.9 Signalements, favoris, pastille de messages (F-CLI-53, F-ADM-22, F-CLI-16, MKT-02)

- **Fait** : migration `V47__reports_and_favorites.sql` (tables `reports` et `favorites`, réglage
  `reports.rate_limit_per_day` 20).
- **Signalements** : cibles annonce, établissement, avis, message (seulement d'une conversation à laquelle on participe)
  et personne (pas soi-même) ; motifs fraude, contenu inexact, abus, autre ; un seul signalement ouvert par personne et
  par cible (le répéter renvoie le même) ; limite par jour ; alerte administrateur à l'ouverture ; l'administrateur traite
  avec une note, tracée au journal d'audit (`REPORT_HANDLED`).
- **Favoris** : ajouter et retirer sont sans effet s'ils sont déjà faits ; seules les annonces en ligne ; page
  `/mes-favoris` ; événement `add_to_wishlist` à l'ajout (id d'événement commun Pixel et API).
- **Pastille** : le nombre de messages non lus est affiché dans l'en-tête à côté de « Messages », relu à chaque
  changement de page.
- **Événements** `generate_lead` : déjà envoyés à l'essai, à l'offre et au blocage (4.3 à 4.6).
- **Champs obligatoires** : le motif du signalement (préselectionné : fraude) ; rien d'autre.
- **Preuves** : `ReportFavoriteIT` (7 tests) ; `layout.spec.ts` (pastille) ; e2e `Messagerie` (pastille à 1) et
  `Favoris et signalements`.
- **Compléments** : `PublicParking` expose maintenant son `id` (pour le signalement).
- **Limites** : le signalement d'un message se fait par l'API ; le bouton n'est pas encore dans le fil de messagerie
  (« Partiel »). Il n'y a pas de bouton « signaler » sur les avis dans les écrans.
- **À tester à la main** : donner un avis après une location terminée ; répondre en tant qu'établissement ; masquer puis
  rétablir un avis ; mettre une annonce en favori puis la retirer ; signaler une annonce et la traiter dans
  `/admin/signalements` ; vérifier la pastille après une réponse de l'établissement.

## 4.10 et 4.11 : carte, annonce retirée, flux Meta, WhatsApp, aide Google (18/12/2026)

Les deux étapes sont dans le même commit (les fichiers `fr.json`, le client d'API et l'e2e sont communs).

### 4.10 Carte (F-CLI-13)

- **Fait** : `V48__map.sql` (réglages `map.tile_url`, `map.api_key`, `map.attribution`, `map.center_lat`, `map.center_lng`) ;
  `GET /api/v1/public/map` (`MapConfigService`, `PublicMapController`) ; page `/carte` avec Leaflet (chargé seulement dans le
  navigateur) et tuiles raster Geoapify, pastilles aux couleurs de la charte, fenêtre vers la page de l'établissement,
  bouton « Autour de moi » (géolocalisation du navigateur) ; lien « Carte » dans l'en-tête.
- **Sans clé** (développement, tests) : l'API répond `enabled=false`, sans point ni adresse de tuiles ; la page affiche un
  message et un lien vers la liste ; aucune requête vers Geoapify n'est faite.
- **Preuves** : `MapIT` (2 tests : sans clé rien n'est exposé ; avec clé, seuls les établissements validés qui ont une
  position) ; `map-page.spec.ts` ; e2e `Carte` (aucune requête `geoapify`).
- **Validé** : la clé Geoapify est une clé de navigateur : elle est lue en base (réglage `map.api_key`) et envoyée au
  navigateur ; elle doit être limitée aux domaines du site chez Geoapify. Les points sont limités à 500.
- **Partiel** : « Autour de moi » centre la carte sur la position ; il ne filtre pas encore la liste par distance.
- **À tester à la main** : saisir une vraie clé dans `settings` (`map.api_key`), ouvrir `/carte`, vérifier les tuiles,
  l'attribution, les pastilles et le bouton « Autour de moi ».

### 4.11 SEO-06, flux Meta, WhatsApp, aide Google

- **SEO-06 (fait)** : `V49__removed_listings.sql` (réglage `seo.removed_days` = 90). Une annonce archivée ou vendue reste
  en ligne pendant ce délai avec « Plus disponible » ou « Vendu » (disponibilité `OutOfStock` dans le JSON-LD, boutons
  de réservation et d'achat retirés, lien vers les annonces du même type), puis la page répond **410** (aussi au rendu
  serveur). Elle sort du plan du site et du flux Meta dès son retrait. La date de retrait est la dernière mise à jour de
  l'annonce archivée (une annonce archivée n'est plus modifiable). Preuves : `RemovedListingIT` (5 tests), e2e
  `Annonce retirée`.
- **Flux Meta, MKT-12 (fait)** : `GET /feeds/meta-vehicles.xml` (relayé par le serveur de rendu, comme `sitemap.xml`),
  RSS avec l'espace de noms Google : identifiant, titre, description, prix en XOF (le prix du jour pour une location),
  disponibilité, état, lien, photo, marque, modèle, année, kilométrage, carburant, boîte, ville. Il est lu à la demande
  et mis en cache une heure par le navigateur ou le relais. Preuves : `MetaFeedIT` (2 tests), e2e `Annonce retirée`.
- **WhatsApp, MKT-14, option C (fait)** : le lien `wa.me` vers le numéro professionnel (celui de l'établissement) n'est
  donné dans la conversation qu'une fois les coordonnées débloquées (essai confirmé, achat bloqué ou location confirmée,
  via `ContactUnlockSource`), avec la référence de l'annonce dans le message prérempli. « Partager sur WhatsApp » est sur
  chaque fiche, sans condition. Preuves : `PurchaseIT.fCli33_…` (pas de lien avant, lien après) ; `messages-view.spec.ts`.
- **Aide Google Business Profile, SEO-23 (fait)** : page `/espace/visibilite` (quatre étapes et le lien de la page
  ParkiMarket de l'établissement à copier). Facultative. `WorkspaceParking` expose le `slug`.
- **Partiel** : le message prérempli avec l'annonce n'a pas de test d'intégration (la conversation de test n'a pas de
  message lié à une annonce) ; MKT-15 (liens UTM à copier) appartient au lot 6.
- **À tester à la main** : ouvrir `/feeds/meta-vehicles.xml` dans le navigateur ; archiver une annonce et voir « Plus
  disponible » ; cliquer « Contacter sur WhatsApp » après un blocage d'achat ; lire `/espace/visibilite`.

## 4.13 Compléments demandés avant la validation (18/12/2026)

Étape unique, plusieurs commits. Les choix « À valider » de 4.3 à 4.11 sont validés, sauf le choix 3 (rétablissement ou
remboursement d'un acompte tardif), appliqué comme demandé.

| # | Demande | Commit | Preuve |
| --- | --- | --- | --- |
| 0 | Acompte tardif : blocage rétabli si personne d'autre n'a bloqué le véhicule, sinon remboursement | `921ddd6` | `PurchaseIT.rg30_aDepositPaidAfterTheDelay*` (2 tests) |
| 1 | Décision de l'admin sur un achat contesté (remise ou désistement) : libérer les fonds ou rembourser en tout ou en partie, motif obligatoire, journal d'audit, deux parties prévenues, alerte close. Réutilisable au lot 5 (`AlertDecision`) | `3f4ab02` | `PurchaseIT.fAdm_*` (5 tests), `alerts.spec.ts` |
| 2 | Bon de vente PDF (OpenPDF) côté client et côté établissement ; achats dans « Mes paiements » (`kind` = VENTE) | `494328b` | `PurchaseIT.fCli34_*`, `fCli35_*`, `OwnerRoutesAccessIT` |
| 3 | F-PRO-43 vente hors plateforme : annonces fermées, véhicule vendu, aucune commission, alerte `SALE_OFF_PLATFORM` après un essai ou une offre | `efa9aff` | `SoldElsewhereIT` (5 tests) |
| 4 | « Signaler » sur un message reçu et un avis ; décisions « Classer », « Avertir » (texte de l'admin envoyé à la personne visée), « Suspendre » (décision enregistrée, puis fiche de la personne où la suspension existe) | `2984f77` | `ReportFavoriteIT.fAdm22_*`, `admin-reports.spec.ts`, `messages-view.spec.ts` |
| 5 | Avis récents (3) et note moyenne au tableau de bord (F-PRO-60) | `268b86f` | `ReviewIT.fPro60_*` |
| 6 | « Autour de moi » : la liste est triée par distance (`sort=DISTANCE&lat&lng`), distance affichée | `f06804d` | `DistanceSearchIT` (3 tests), `map-page.spec.ts` |
| 7 | Tests manquants : `add_to_wishlist` et `generate_lead` avec `event_id`, message WhatsApp avec l'annonce, page `/espace/visibilite` | `15e83ee` | `tracking.spec.ts`, `PurchaseIT.mkt14_*`, `owner-visibility.spec.ts` |

**Choix pris sans l'utilisateur (validés le 18/12/2026, sauf objection après vos tests)**

1. Décision sur un achat contesté : `LIBERER` verse les fonds à l'établissement moins la commission (taux figé) ;
   `REMBOURSER` rembourse le montant saisi (tout si vide, jamais plus que ce qui est bloqué) puis libère le reste. Pour
   un désistement contesté, un remboursement total rend l'acompte (`REMBOURSE`), sinon il est conservé.
2. « Suspendre » sur un signalement ne suspend pas seul : il enregistre la décision et ouvre la fiche de la personne,
   où la suspension (avec motif) existe déjà (F-ADM-10). « Avertir » exige un texte. Sans personne identifiée (cible
   disparue), seul « Classer » est possible.
3. Signaler **une personne** : le client ne connaît jamais l'identifiant d'une autre personne (confidentialité). Le
   signalement part donc d'un message reçu ; l'admin voit la personne visée (`subjectUserId`) et peut l'avertir ou la
   suspendre. L'API accepte aussi la cible `UTILISATEUR` (testée).
4. Vente hors plateforme : refusée (409) si un blocage d'achat est actif ou si le véhicule est déjà vendu ; la note est
   facultative. L'alerte s'ouvre seulement si un essai ou une offre existe sur les annonces en cours du véhicule.
5. `generate_lead` est maintenant relié à `Lead` chez Meta (MKT-11) : il manquait dans la table de correspondance, ce
   que le nouveau test a révélé. Chaque événement porte un `event_id` (`lead-<identifiant>`, `wishlist-<annonce>`).
6. Tri par distance : formule de haversine en SQL sur les coordonnées de l'établissement ; sans position, ou pour un
   établissement sans coordonnées, il retombe sur « plus récentes ». Migration `V50` : colonne `reports.decision`.

**Limites connues, à signaler**

- **API Conversions côté serveur** : ajoutée après la validation de la 4.13 (voir « 4.14 » ci-dessous).
- Test de la carte avec une vraie clé Geoapify : à faire à la main par vous (convenu).
- Lecture des conversations par l'admin (F-ADM-41) : lot 5 (convenu).

**À essayer à la main**

1. Admin, « À traiter » : contester une remise (client), puis choisir « Rembourser » avec un montant partiel ; les deux
   parties reçoivent la notification.
2. « Mes achats » et « Ventes » : télécharger le bon de vente d'une vente conclue ; « Mes paiements » : l'acompte en
   ligne apparaît avec un lien vers « Mes achats ».
3. Fiche d'un véhicule en vente : « Déclarer vendu ailleurs » ; si un client avait demandé un essai, une alerte
   apparaît chez l'admin.
4. Signaler un message reçu, puis chez l'admin : « Avertir » (texte) et « Suspendre ».
5. Tableau de bord de l'établissement : bloc « Avis récents ».
6. Carte, « Autour de moi » : la liste des annonces sous la carte, du plus proche au plus lointain.

## 4.14 API Conversions pour AddToWishlist et Lead (MKT-10, MKT-11)

Demandé à la validation de la 4.13. Même principe que `Purchase` : le navigateur envoie l'événement au Pixel avec un
`event_id` (`wishlist-<annonce>`, `lead-<essai, offre ou achat>`) puis le confirme à `POST /api/v1/me/tracking/events`
avec ce même identifiant, **seulement si la publicité est acceptée** ; le serveur le garde (table `marketing_events`,
migration `V51`, une seule ligne par `event_id`) et une tâche planifiée l'envoie à Meta (drapeau `tracking.meta` actif),
avec le seul identifiant haché SHA-256, sans montant ni donnée personnelle. Un envoi qui échoue est retenté.
Preuves : `TrackingIT` (déduplication, accord, drapeau coupé, retry, accès anonyme refusé), `tracking.spec.ts`.
Choix : l'identifiant d'événement doit avoir la forme `wishlist-<uuid>` ou `lead-<uuid>` (sinon 400). Les choix « À valider »
de la 4.13 sont validés, sauf objection après vos tests.

## 4.12 Clôture du lot 4 : tableau de vérification (refait le 18/12/2026, après la 4.13)

« Fait » = le code existe et un test le prouve. Le lot **n'est pas présenté comme validé** : il attend votre accord.

### Ligne du lot 4 (16.1)

| Fonctionnalité ou règle | État | Preuve |
| --- | --- | --- |
| F-CLI-13 Carte, recherche autour de moi | Fait ; seul le test avec une vraie clé Geoapify est reporté (vous le ferez à la main) | `MapIT`, `DistanceSearchIT`, `map-page.spec.ts`, e2e `Carte` |
| F-CLI-16 Favoris | Fait | `ReportFavoriteIT.fCli16_*`, e2e `Favoris et signalements` |
| F-CLI-30 Demande d'information | Fait | `MessagingIT`, e2e `Messagerie` |
| F-CLI-31 Demande d'essai | Fait | `SaleIT.fCli31_*` |
| F-CLI-32 Offre de prix | Fait | `SaleIT.fCli32_*` |
| F-CLI-33 Réservation d'achat (72 h réglables, avec ou sans acompte) | Fait (acompte tardif : blocage rétabli ou remboursement) | `PurchaseIT.fCli33_*`, `rg30_*`, e2e `Vente` |
| F-CLI-34 Finalisation : solde en ligne ou en espèces, remise, bon de vente | Fait | `PurchaseIT.fCli34_*`, `referenceSale*` |
| F-CLI-35 Mes achats : historique, documents, paiements | Fait | `PurchaseIT.fCli35_*`, e2e `Vente` |
| F-CLI-51 Avis | Fait | `ReviewIT`, e2e `Vente` (avis 4/5) |
| F-CLI-52 Messagerie | Fait | `MessagingIT`, `ContactMaskingTest`, `messages-view.spec.ts` |
| F-CLI-53 Signalement : annonce, établissement, avis, message, personne | Fait : boutons sur l'annonce, l'établissement, un avis et un message ; la personne est signalée via son message (voir choix 3) | `ReportFavoriteIT.fCli53_*`, `messages-view.spec.ts`, e2e `Favoris et signalements` |
| F-PRO-04 Gestionnaires | Fait (validé en 4.1) | `ParkingManagerIT`, e2e `Gestionnaires` |
| F-PRO-22 Location et vente à la fois | Fait | `PurchaseIT.fPro22_*`, `rg32_*` |
| F-PRO-40 Essais et offres : accepter, refuser, proposer | Fait | `SaleIT.fPro40_*` |
| F-PRO-41 Suivi des véhicules bloqués, acompte, date limite | Fait | `PurchaseIT`, e2e `Vente` |
| F-PRO-42 Conclure une vente | Fait | `PurchaseIT.referenceSaleA_*`, `referenceSaleB_*`, `f_pro42_*` |
| F-PRO-43 Vente hors plateforme | Fait | `SoldElsewhereIT` |
| F-PRO-60 Avis récents au tableau de bord | Fait | `ReviewIT.fPro60_*` |
| F-ADM-21 Modération des avis | Fait | `ReviewIT` (masquage, motif, moyenne) |
| F-ADM-22 Signalements : classer, avertir, suspendre | Fait | `ReportFavoriteIT.fAdm22_*`, `admin-reports.spec.ts` |
| RG-30 Blocage d'achat (72 h, acompte) | Fait | `PurchaseIT.rg30_*` |
| RG-31 Désistement : acompte conservé moins la commission | Fait | `PurchaseIT.rg31_*`, `referenceSaleA_*` |
| RG-32 Vente conclue : véhicule vendu, annonces fermées, locations futures annulées après avertissement | Fait | `PurchaseIT.rg32_*` |
| RG-33 Commission sur le prix final | Fait | `PurchaseIT.rg33_*`, `referenceSaleB_*` |
| RG-40, RG-41 Avis | Fait | `ReviewIT` |
| Cas croisés et fraude (8.5) : location en cours, alerte de prix | Fait | `PurchaseIT.fPro22_*`, `f_pro42_*` |
| Cas croisés (8.5) : vente hors plateforme après un essai ou une offre | Fait | `SoldElsewhereIT.s8_5_*` |
| Événements `add_to_wishlist` et `generate_lead` (MKT-02, MKT-10) : Pixel et API Conversions avec le même `event_id`, seulement si la publicité est acceptée, données hachées | Fait | `TrackingIT.mkt10_addToWishlist*`, `mkt10_aLead*`, `mkt10_marketingEvents*`, `tracking.spec.ts` |
| Pastille de messages non lus dans l'en-tête | Fait | `layout.spec.ts`, e2e `Messagerie` |
| SEO-06 Annonce retirée : 90 jours puis 410 | Fait | `RemovedListingIT`, e2e `Annonce retirée` |
| MKT-12 Flux catalogue Meta | Fait | `MetaFeedIT`, e2e `Annonce retirée` |
| MKT-14 WhatsApp, option C, message prérempli avec l'annonce | Fait | `PurchaseIT.fCli33_*`, `mkt14_*`, `messages-view.spec.ts` |
| SEO-23 Aide Google Business Profile | Fait | `owner-visibility.spec.ts` |
| Exemples 8.3 (location) et 16.4 (ventes de référence) | Fait, sans changement des montants attendus | `PricingServiceTest`, `PurchaseIT.referenceSale*`, e2e `Vente` |
| Décision de l'admin sur litiges et contestations d'achat (SEC-10, 13.2 « décision rendue ») | Fait ; l'écran complet des litiges de location reste au lot 5 | `PurchaseIT.fAdm_*`, `alerts.spec.ts` |

### Lignes de 13.2 concernées par le lot 4

| Événement | État | Preuve |
| --- | --- | --- |
| Demande d'essai, offre, contre-offre : client et parking, app et SMS | Fait | `SaleIT` (notifications), `NotificationIT` |
| Blocage d'achat qui expire dans 12 h : client et parking | Fait | `PurchaseIT.s13_2_aHoldExpiringWithinTheReminderDelayIsAnnouncedOnlyOnce` |
| Nouveau message : destinataire, app, SMS si non lu après 1 h | Fait | `MessagingIT.s13_2_*` |
| Litige ouvert, décision rendue : les deux parties | Fait (achats) : ouverture alerte l'admin, la décision prévient les deux parties | `PurchaseIT.f_cli35_aDisputeBlocksTheFundsAndAlertsTheAdmin`, `fAdm_*` |
| Avertissement après signalement : la personne visée | Fait | `ReportFavoriteIT.fAdm22_aWarningReaches*` |

### Écarts de méthode à connaître

- Les étapes **4.3 à 4.6** sont dans un seul commit (`f882085`), les étapes 4.8 et 4.9 dans un second (`7f7aed8`), les
  étapes 4.10 et 4.11 dans un troisième : la règle « une fonctionnalité, un commit » n'a pas été tenue, pour travailler
  sans arrêt pendant votre absence.
- `SaleIT` ne tourne plus deux fois : `PurchaseIT` hérite maintenant de `SaleSupport` (aides communes), pas de `SaleIT`.
  Aucun test n'a été supprimé : le nombre total de tests tient compte de ce changement.
- Les tests `VehicleTest` et `VehicleIT` ont été adaptés à la fermeture du « vendu » manuel (RG-32), voir plus haut.

## Notes ajoutées le 17/12/2026

- **4.9** : le signalement vise aussi un message ou un utilisateur (en plus de l'annonce, de l'établissement et de l'avis).
- **Avant la mise en production** (CGU, CDP) : lecture des conversations par l'admin en cas de litige ou de signalement
  (F-ADM-41, lot 5) et durée de conservation des messages.

## Déplacé vers le lot 3 (fait)

| Ce qui était prévu au lot 4 | Où c'est fait | Preuve |
| --- | --- | --- |
| Reçus PDF du client et de l'établissement (F-CLI-24, F-PRO-34) | **3.18**, avec OpenPDF | `MoneyDocumentsIT.fCli24_*`, `fPro34_*` |
| Historique des paiements du client (F-CLI-50) | **3.18** | `MoneyDocumentsIT.fCli50_*` |
| Relevé avec commission et net, CSV et PDF (F-PRO-61) ; justificatifs de règlement (F-PRO-63, F-ADM-33) | **3.18** | `MoneyDocumentsIT.fPro61_*`, `fAdm33_*`, `fPro63_*` |
| Alerte « terminée sans encaissement sous 24 h » (8.5, location) | **3.18** (les contrôles croisés sur les ventes restent à la 4.7) | `ReservationDeadlinesIT.r8_5_*` |
| Notification « Nouvelle réservation à confirmer » (13.2) au propriétaire et aux gestionnaires actifs, application et SMS | Avant la 4.2 | `NotificationIT.s13_2_aReservationToConfirmIsAnnounced*` |
| Écrans d'administration et tableaux de bord (F-ADM-01, 30, 31, 50, 53, F-PRO-60, F-PRO-15, F-PRO-30), écrans d'identité (F-CLI-05, F-ADM-12) | **3.15 à 3.17**, au lieu d'une « 4.12 bis » | Voir `docs/bilan-lot3.md` |

## Reste au lot 4 depuis le lot 3

- **Avis récents** du tableau de bord de l'établissement (F-PRO-60) : avec les avis, **4.8**.
- **Cas croisés et fraude** sur les ventes (8.5) : **4.7**.
- **Libération des fonds d'une vente** (8.7) : **4.6**. La libération du lot 3 (`FundsReleaseService`), écrite pour
  la location, devient commune ; ses tests ne doivent pas changer.
- **Fermer le `VENDU` manuel** : aujourd'hui un établissement peut passer un véhicule en `VENDU` à la main sans que
  les annonces, ni les locations futures, soient touchées (RG-32). Fermé en **4.5**.
- **Événements de mesure** `add_to_wishlist` et `generate_lead` (MKT-02) : **4.9**.

## À savoir avant de reprendre

- Après un `/clear`, relire dans l'ordre : `CLAUDE.md`, ce fichier, `docs/avancement.md`, `docs/questions-ouvertes.md`.
- Tests d'intégration : la base de développement est le conteneur `parkimarket-postgres`. Un PostgreSQL Windows
  natif occupe les ports 5432 et 5433 ; le conteneur a été republié sur **5434** (`DB_PORT=5434`). Parcours
  Playwright : `DB_PORT=5434 PW_CHANNEL=msedge npm run e2e`.
