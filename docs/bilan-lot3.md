# Bilan du lot 3 « Location et argent »

Rédigé pendant l'exécution autonome des étapes 3.7 à 3.14 (nuit du 15 au 16 décembre 2026). Pour chaque
étape : le plan, puis ce qui est fait. Les choix faits sans validation sont marqués **À valider** et repris
dans `docs/questions-ouvertes.md`.

## Changement de la 3.6 (validé le 16/12/2026)

Mode mixte : le client ne choisit pas le pourcentage. L'acompte est le minimum exigé (celui de
l'établissement, ou 30 % pour un client absent deux fois). Sans acompte exigé, le mode mixte n'est pas
proposé (409 `MIXED_NOT_AVAILABLE`). Livré avec la 3.7 (même commit), tests de `DirectPaymentIT` adaptés ;
le réglage `payment.default_deposit_percent` n'est plus lu (supprimé par la migration V31).

## 3.7 Annulation et remboursements

**Plan.** Migration V31 : `reservations.cancelled_by`, réglages du barème 9.3 (fenêtre en heures et
pourcentages avant/après, par politique), seuil d'alerte des annulations par l'établissement, retrait de
`payment.default_deposit_percent`. Domaine : `Reservation.cancelByClient/cancelByParking`, fonction pure
`CancellationScale`. Paiement : remboursements partiels (`PARTIELLEMENT_REMBOURSE`), alerte « À traiter »
quand la passerelle refuse, remboursement manuel de l'administrateur (F-ADM-36, motif obligatoire, audité).
API : `POST /me/reservations/{id}/cancel`, `POST /owner/reservations/{id}/cancel`,
`POST /admin/payments/{reference}/refund`. Champs obligatoires : le motif du remboursement manuel (audit,
F-ADM-36) ; le reste facultatif.

(Suite complétée étape par étape ci-dessous.)

**Fait (3.7).** Barème 9.3 lu dans les réglages (`cancellation.*`), calcul pur `CancellationScale`. Annulation
client (`POST /me/reservations/{id}/cancel`, devis `GET …/cancellation-quote`) : sans frais tant que la
réservation attend (paiement ou réponse), barème sur les sommes payées en ligne seulement (RG-22), en mixte
sur l'acompte ; paiement encaissé en direct : 409 `CANCEL_AFTER_COLLECTION` (à régler avec l'établissement).
Annulation par l'établissement (`POST /owner/reservations/{id}/cancel`) : 100 % remboursé, alerte
`PARKING_CANCELLATIONS` au-delà de 3 annulations en 30 jours (réglages). Remboursements partiels
(`PARTIELLEMENT_REMBOURSE`), refus de la passerelle : remboursement `ECHOUE`, alerte `REFUND_FAILED` dans
« À traiter », client prévenu que c'est en cours. Remboursement manuel `POST /admin/payments/{ref}/refund`
(motif obligatoire, audité). RG-21 : la commission sur l'argent en ligne se calcule à la libération des fonds
(3.8) sur ce que l'établissement garde, donc après le remboursement.
Tests : `CancellationScaleTest`, `CancellationIT` (10), `DirectPaymentIT` adapté.
**Choix sans validation (À valider).** Annulation après encaissement en direct refusée ; annulation
impossible une fois la location en cours ; le barème s'applique au paiement entier (frais de service compris).

## 3.8 Libération des fonds et soldes — fait

- Migration V32 (remise/retour, `payouts`, `payout_accounts`, réglages `payment.auto_release_hours`, `payment.long_rental_*`).
- « Véhicule remis » exige `IdentityService.requireVerified` sans chauffeur (RG-14) ; « Véhicule rendu » libère les fonds payés en ligne.
- Libération automatique 48 h après la fin prévue, et 50 % après 24 h au-delà de 7 jours (tâches planifiées ShedLock) ; un litige garde les fonds bloqués.
- Reversement = montant libéré − commission retenue (calculée sur ce que l'établissement garde après remboursement, RG-21). Les cas de l'exemple 8.3 sont couverts par `FundsReleaseIT` : en ligne 75 000 → plateforme garde 7 500 et doit 67 500 ; espèces → l'établissement doit 7 500 ; acompte mixte de 20 % → 7 500 reversés et rien dû.
- Soldes : `GET /owner/balance`, `GET /admin/balances`. Coordonnées de reversement : `GET/PUT /owner/payout-account`, facultatives, alerte seulement.
- Choix sans validation : voir `docs/questions-ouvertes.md` (lignes « Libération des fonds », « Coordonnées de reversement »). Le champ `fundsState` de la réservation (BLOQUES, LIBERES, REMBOURSES) sert l'écran client.

## 3.9 Règlements — fait

- Migration V33 : table `settlements` immuable (déclencheur), `settlement_id` sur reversements et commissions.
- Règlement : sens, montant et moyen obligatoires, référence et note facultatives ; le serveur refuse tout écart avec le solde net (409 `SETTLEMENT_MISMATCH`), rien à régler (409 `NOTHING_TO_SETTLE`). Verrou consultatif par propriétaire contre les doubles règlements. Journal d'audit et notification au propriétaire.
- Correction : règlement inverse (`POST /admin/settlements/{id}/reverse`, motif obligatoire), une seule fois.
- Scénario « Règlement avec compensation » de 16.4 : plateforme doit 67 500, propriétaire doit 22 500, net 45 000, tout passe à REGLEE et REVERSE (`SettlementIT`).
- Commission contestée par le client : jamais soldée tant qu'elle est bloquée.

## 3.10 Parcours de réservation du client — fait

Plan (champs obligatoires et règle qui les justifie) : dates de début et de fin (RG-10, RG-11, prix exact) ; date de naissance et date du permis seulement sans chauffeur et seulement si le serveur ne les connaît pas encore (RG-14). Tout le reste est facultatif : chauffeur, options. Le mode de paiement est proposé avec le premier mode ouvert présélectionné.

- Trois écrans, d'après `Fiche.dc.html` et `Mobile.dc.html` : (1) dates et options, (2) récapitulatif du prix exact (`PriceSummary`) et choix du paiement (`PaymentChoice`) ; (3) suivi de la réservation, avec paiement en ligne et annulation.
- Backend ajouté : `POST /me/reservations/quote` (prix exact et modes ouverts à ce client, sans rien enregistrer ; le mode mixte n'apparaît que si un acompte est exigé, le paiement direct seulement si l'établissement l'accepte et que le module est ouvert), `GET /me/reservations`, `GET /owner/parkings/{id}/reservations`. Tests : `ReservationListIT`.
- Bouton « Réserver » sur la fiche : un seul bouton terracotta par écran (barre du bas sur téléphone, colonne de prix sur ordinateur).
- Annulation : le client voit d'abord ce qu'il récupère (9.3) puis confirme ; le texte change selon qu'il a payé en ligne ou non.
- Page `/mock-paiement/:reference` : faux agrégateur de développement et de test uniquement. L'adresse de paiement du faux agrégateur utilise désormais la référence du paiement.
- e2e : le parcours du lot 2 se prolonge par un second client qui réserve et paie en ligne (« Paiement attendu » devient « Confirmée » ou « En attente de l'établissement »).
- Écart avec les maquettes : pas d'icônes dans les options de paiement ; pas de calendrier de disponibilités sur l'écran des dates (le serveur refuse les dates prises avec une phrase claire, `RESERVATION_OVERLAP`).
- Reporté : la réponse « Avez-vous bien payé X FCFA ? » (3.6) n'a pas d'écran, la réservation n'expose pas encore la référence du paiement direct. À faire avant la mise en production.

## 3.11 Espace de l'établissement — fait

- Écran `Réservations` : liste filtrable par statut, actions limitées à celles que 9.6 autorise (accepter, refuser, paiement reçu avec montant prérempli, véhicule remis, véhicule rendu, client non présenté, annuler avec avertissement). Le refus de remise sans identité validée est expliqué en clair (RG-14).
- Écran `Finances` : solde dû par la plateforme, dû par l'établissement, net et contesté ; coordonnées de reversement facultatives ; historique des règlements.
- Exports CSV (F-PRO-61, F-PRO-63) : séparateur « ; », UTF-8 avec BOM, dates en heure de Dakar (`shared/csv/csv.ts`, testé).
- Aucun bouton terracotta (actions secondaires) : le seul est réservé à l'action principale d'un écran qui en a une.

## 3.12 Administration des soldes, règlements et remboursements — fait

- Écran `Finances` : soldes de tous les propriétaires avec quelque chose d'ouvert, plus ancienne dette, export CSV (F-ADM-30, F-ADM-32).
- Écran de règlement : le sens et le montant sont ceux du solde net (affichés, non saisissables) ; moyen obligatoire, référence et note facultatives ; historique avec correction par règlement inverse et motif obligatoire (F-ADM-33, F-ADM-34).
- Écran de remboursement manuel (F-ADM-36) : référence du paiement, montant facultatif (tout le reste si vide), motif obligatoire.

## 3.13 Notifications — fait

- Centre de notifications (`GET /me/notifications`, lecture d'une ou de toutes), préférences SMS et e-mail (`GET/PUT /me/notification-preferences`), écran `/mes-notifications` (liens dans « Mon compte »). Chacun ne voit que les siennes (SEC-03).
- Un canal coupé n'est ni utilisé ni inscrit dans les canaux du message ; l'application reste toujours active. Les codes OTP et alertes de sécurité ne passent pas par `NotificationService` et ne se coupent donc pas.
- Rappels : la veille du début et avant le retour (réglages), une fois chacun (tâche planifiée ShedLock). Relance J+7 d'une commission espèces restée due (une fois). Les liens des messages au client pointent vers `/mes-reservations/{id}`.
- Déjà fait avant : confirmations, refus, expirations, annulations, paiement et remboursements, demande de confirmation des espèces, commission due, règlement enregistré, validation d'établissement, d'annonce et de pièces.
- Reporté, faute de règle écrite : le blocage des espèces (seuils non fixés par le cahier) ; les événements de lots suivants (messages, litiges, essais, offres, appels d'offres, import).
- Tests : `NotificationIT` (4 tests).

## 3.14 Mesure — fait

- Réglages `tracking.google`, `tracking.meta`, identifiants GTM, GA4 et Pixel en base, saisis dans `/admin/mesure` (aucun identifiant dans le code). `GET /public/tracking` ne publie que ce qui est actif.
- Bandeau de consentement : mesure d'audience et publicité séparées, « Tout refuser » en un clic ; rien n'est chargé avant la réponse (vérifié par un test e2e qui surveille les requêtes). Consent Mode mis à jour avec le choix réel avant tout envoi.
- Événements : `search`, `view_item`, `begin_checkout`, `purchase` (à la confirmation, une fois par réservation), `sign_up`, avec leur équivalent Meta (MKT-11). `add_to_wishlist` et `generate_lead` restent à brancher avec les lots qui créent leurs écrans.
- API Conversions : événement `Purchase` serveur (tâche planifiée), uniquement si le client a accepté la publicité, une fois par réservation, `event_id` identique à celui du Pixel, `external_id` haché en SHA-256, jamais de donnée d'identité ni de plaque. Interface `MetaConversionsGateway` avec envoi simulé tant que `META_CAPI_TOKEN` est vide.
- MKT-05 : source et campagne gardées dans le navigateur puis enregistrées sur la réservation (`utm_source`, `utm_campaign`).
- Tests : `TrackingIT` (4 tests), `consent.spec.ts`, `tracking.spec.ts`, e2e du bandeau.

## Fin du lot 3

### Critère « Terminé quand » (cahier, lot 3)
- « Les 3 cas de l'exemple 8.3 donnent exactement les soldes attendus » : couverts par `FundsReleaseIT` (paiement en ligne : la plateforme garde 7 500 et doit 67 500 ; espèces : l'établissement doit 7 500 ; acompte de 20 % : 7 500 reversés, rien dû) et par `SettlementIT` (compensation : 67 500 − 22 500 = 45 000, tout passe à REGLEE et REVERSE). Aucun montant attendu d'un test existant n'a été modifié.
- « Aucune double réservation possible sous charge concurrente » : contrainte d'exclusion PostgreSQL et test de concurrence du lot 3.3 (`ReservationCalendarIT`), inchangés et verts.

### Décisions prises sans validation
Toutes sont dans `docs/questions-ouvertes.md`, colonne « À valider » ou « À traiter » : barème d'annulation, annulation par l'établissement, libération des fonds, coordonnées de reversement, règlements, préférences, rappels, relance et blocage des espèces, drapeaux et jeton de mesure, consentement.

### À tester à la main
1. Réserver un véhicule en paiement en ligne avec le faux agrégateur (`/mock-paiement/…`), annuler et lire le montant récupéré avant de confirmer.
2. Côté établissement : accepter, « Paiement reçu » sur une réservation en direct, « Véhicule remis » sans pièce validée (le refus doit être expliqué), puis « Véhicule rendu » et vérifier `Finances`.
3. Côté administrateur : enregistrer un règlement, le corriger par un règlement inverse, rembourser un paiement en partie.
4. Notifications : couper le SMS, annuler une réservation, vérifier que le message reste dans l'application.
5. Mesure : renseigner de vrais identifiants dans `/admin/mesure`, accepter la publicité, vérifier dans l'extension du Pixel que `Purchase` porte le même `event_id` que l'événement serveur.
6. Sur un téléphone de 360 px : réservation en trois écrans, un seul bouton terracotta par écran.

### Écarts avec les maquettes et limites connues
- Pas d'icônes dans le choix du paiement.
- Les étapes 3.10 à 3.14 partagent des fichiers (textes, routes, API générée) : elles ont été vérifiées ensemble (un `verify` backend, lint, tests, build et e2e) puis commitées en un seul commit, au lieu d'un par étape.

## Retours avant validation (16/12/2026)

- « Avez-vous bien payé X FCFA ? » (8.4, étape 5) : sur la page de la réservation et dans la notification, « Oui » ou « Non ».
- F-CLI-20 : calendrier sur l'écran des dates, jours indisponibles grisés ; `RESERVATION_OVERLAP` reste le dernier recours.
- Deux défauts de la nuit, trouvés par le nouveau parcours e2e et corrigés : « Confirmer les espèces reçues » n'envoyait rien ; les pages connectées du lot 3, ouvertes par lien direct ou rechargées, renvoyaient à l'accueil (rendu serveur sans session).
- Tests : `DirectPaymentIT` (question exposée puis retirée après la réponse), `availability-calendar.spec.ts`, parcours e2e du lot 2 prolongé (« Non » depuis la réservation, « Oui » depuis la notification, jour grisé).
- Alertes dans « À traiter » (F-ADM-02) : les quatre types existants avec leurs liens, traitement avec note obligatoire, onglet « Traitées », e-mail aux administrateurs. Tests : `AdminAlertIT` (7 tests, dont le cas mixte) et étape e2e dans le parcours du lot 2.

## Vérification du lot 3 entier (16/12/2026)

Établie en relisant le code, les écrans et les tests, pas le journal. **Fait** : utilisable (API et écran quand il en
faut un) et prouvé. **Partiel** : une partie manque, précisée. **Absent** : rien d'utilisable. « API seule » veut dire
que le serveur est fait et testé mais qu'aucun écran ne l'appelle. La dernière colonne propose où placer ce qui reste.

### Fonctionnalités (ligne du lot 3, 16.1)

| Réf. | Fonctionnalité | État | Preuve | Ce qui manque, et où le placer |
| --- | --- | --- | --- | --- |
| F-CLI-05 | Vérification d'identité | **Partiel** (API seule) | `IdentityIT.f_cli05_*` | Aucun écran pour envoyer CNI et permis, ni pour la validation au guichet. **3.15, avant la 4.2** |
| F-CLI-20 | Choix des dates | Fait | `MaintenanceApiIT.f_cli20_*`, `availability-calendar.spec.ts`, e2e lot 2 | |
| F-CLI-21 | Options | Fait | `PricingServiceTest.f_cli21_*` | Le km supplémentaire se facture au retour (RG-16, lot 5) |
| F-CLI-22 | Récapitulatif | Fait | `ReservationListIT.f_cli22_*`, `PricingServiceTest.f_cli22_*` | |
| F-CLI-23 | Choix du mode de paiement | Fait avec le faux agrégateur | `ReservationListIT.f_cli23_*`, `DirectPaymentIT` | Agrégateur réel : voir « Contenu » |
| F-CLI-24 | Confirmation | **Partiel** | `ReservationCalendarIT`, `NotificationIT.s13_2_anAutomaticConfirmation*` | Numéro et notification faits, **reçu PDF absent**. **4.6** (OpenPDF) |
| F-CLI-25 | Mes réservations | Fait (corrigé ici) | `reservation-list.spec.ts`, `ReservationListIT.f_cli27_*` | Les onglets par statut manquaient |
| F-CLI-26 | Annulation | Fait | `CancellationIT` (10 tests), `CancellationScaleTest` | |
| F-CLI-50 | Historique des paiements | **Absent** | aucune | Ni endpoint, ni écran, ni PDF. **4.6**, avec « Mes achats » |
| F-CLI-55 | Notifications | Fait | `NotificationIT` | Détail par événement dans le second tableau |
| F-PRO-05 | Politique de location | Fait | `ListingIT`, `DirectPaymentIT.f_pro05_*` | |
| F-PRO-06 | Coordonnées de reversement | Fait | `FundsReleaseIT.f_pro06_*` | |
| F-PRO-15 | Maintenance | **Partiel** (API seule) | `MaintenanceApiIT.f_pro15_*` | Aucun écran pour poser une indisponibilité. **Lot 5** (opérations) |
| F-PRO-30 | Liste des réservations | **Partiel** | `ReservationListIT.f_pro30_*`, `owner-reservations.spec.ts` | Filtre par statut seulement : manquent véhicule, dates, mode et la vue calendrier. **Lot 5** |
| F-PRO-31 | Accepter ou refuser | Fait | `DirectPaymentIT.f_pro31_*`, `rg18_*` | |
| F-PRO-34 | Encaissement en espèces | **Partiel** | `DirectPaymentIT.s16_4_*`, `r8_4_*`, e2e lot 2 | Montant et commission faits. La date est celle de la saisie (non modifiable) et le **reçu manque**. **4.6** |
| F-PRO-60 | Tableau de bord | **Absent** | aucune | Ni indicateurs, ni écran. **Nouvelle étape 4.12 bis** (la clôture devient la suivante) |
| F-PRO-61 | Relevé des transactions | **Partiel** | `csv.spec.ts` | CSV des réservations affichées, sans commission ni net, pas de PDF. **4.6** |
| F-PRO-62 | Solde avec la plateforme | Fait | `SettlementIT`, `FundsReleaseIT`, e2e lot 2 | |
| F-PRO-63 | Règlements | **Partiel** | `SettlementIT` | Historique et export faits, **justificatifs absents**. **4.6** |
| F-ADM-01 | Indicateurs clés | **Absent** | aucune | **4.12 bis**, avec F-PRO-60 |
| F-ADM-12 | Vérification d'identité client | **Partiel** (API seule) | `IdentityIT.f_adm12_*` | Aucun écran pour valider ou refuser les pièces. **3.15, avant la 4.2** |
| F-ADM-30 | Toutes les transactions | **Absent** | aucune | Le bilan de la 3.12 le donnait pour fait : l'écran livré ne liste que les soldes. **4.12 bis** |
| F-ADM-31 | Taux de commission | **Partiel** (API seule) | `CommissionRateIT.f_adm31_*` | Aucun écran. **4.12 bis** |
| F-ADM-32 | Soldes par propriétaire | Fait | `FundsReleaseIT.f_adm32_*` | |
| F-ADM-33 | Enregistrer un règlement | **Partiel** | `SettlementIT.f_adm33_*` | Manquent le justificatif joint ; un règlement solde tout ce qui est ouvert, sans choix des transactions. **4.6** pour le justificatif |
| F-ADM-34 | Compensation | Fait | `SettlementIT.s16_4_aSingleSettlementCompensates*` | |
| F-ADM-36 | Remboursements | Fait | `CancellationIT.f_adm36_*` | |
| F-ADM-50 | Paramètres généraux | **Partiel** (API seule) | `AdminSettingAuditIT.f_adm50_*` | Seuls les réglages de mesure ont un écran. **4.12 bis** |
| F-ADM-53 | Journal d'audit | **Partiel** (API seule) | `AdminSettingAuditIT.f_adm53_*` | Tout est journalisé, aucun écran pour le lire. **4.12 bis** |

### Contenu et critères (ligne du lot 3, 16.1) et règles

| Réf. | Règle ou critère | État | Preuve | Ce qui manque, et où le placer |
| --- | --- | --- | --- | --- |
| Critère | Les 3 cas de 8.3 donnent les soldes attendus | Fait | `FundsReleaseIT.s8_3_*`, `CommissionCalculatorTest.sec8_3_*` | |
| Critère | Aucune double réservation en concurrence | Fait | `ReservationCalendarIT.rg10_nSimultaneousReservations*` | |
| Contenu | Paiement en ligne avec agrégateur réel | **Absent** | seul `MockPaymentGateway` existe | Attend votre choix (PayDunya ou CinetPay) et un compte marchand. **Étape dédiée avant la mise en production** |
| Contenu | Tableaux de bord | **Absent** | aucune | **4.12 bis** (F-PRO-60, F-ADM-01) |
| RG-10 | Pas de chevauchement, marge comprise | Fait | `ReservationCalendarIT.rg10_*` | |
| RG-11 | Statuts qui bloquent, maintenance | Fait | `ReservationCalendarIT.rg11_*` | |
| RG-12 | Durée facturée | Fait | `PricingServiceTest.rg12_*` | |
| RG-13 | Tarifs semaine et mois | Fait | `PricingServiceTest.rg13_*` | Tarif saisonnier : lot 6, comme prévu |
| RG-14 | Conditions du conducteur | Fait côté serveur | `ReservationDriverIT.rg14_*`, `FundsReleaseIT.rg14_*` | Sans les écrans de F-CLI-05 et F-ADM-12, **aucune remise sans chauffeur n'est possible depuis l'application**. **3.15** |
| RG-15 à 17 | Retard, km, frais de retour | Absent | aucune | Appartient au check-out : **lot 5**, comme prévu |
| RG-18 | Expiration sans réponse | Fait | `DirectPaymentIT.rg18_*` | |
| RG-20 | Annulation par l'établissement | Fait | `CancellationIT.rg20_*` | |
| RG-21 | Commission sur ce qui est gardé | Fait | `FundsReleaseIT.rg21_*` | |
| RG-22 | Espèces annulées, rien de dû | Fait | `CancellationIT.rg22_*` | |
| 8.4 | Déroulement du paiement direct | **Partiel** | `DirectPaymentIT.r8_4_*`, `AdminAlertIT` | Le reçu au client manque (**4.6**). Un « Non » ouvre une alerte « À traiter » ; le litige formel est au **lot 5** |
| 8.5 | Terminée sans encaissement sous 24 h : alerte admin | **Absent** | aucune | **4.7** (cas croisés et fraude). Les deux contrôles sur les ventes y sont déjà |
| 8.6 | Signature, idempotence, expiration à 15 min | Fait | `PaymentIT.sec07_*`, `f_cli26_*`, `r8_6_*` | |
| 8.7 | Libération des fonds d'une location | Fait | `FundsReleaseIT.s8_7_*` | Vente : 4.6 |

### Notifications (13.2), lignes qui concernent le lot 3

| Événement | Destinataires et canaux demandés | État | Preuve (`NotificationIT` sauf mention) | Ce qui manque, et où le placer |
| --- | --- | --- | --- | --- |
| Nouvelle réservation à confirmer | Propriétaire, gestionnaires ; app, SMS | Fait (ajouté ici) | `s13_2_aReservationToConfirmIsAnnounced*`, `s13_2_aRemovedManagerIsNotTold*`, `s13_2_anOnlineReservationIsAnnouncedOnce*` | |
| Réservation confirmée | Client et parking ; app, SMS, e-mail | Fait (ajouté ici) | `s13_2_anAutomaticConfirmation*`, `s13_2_acceptedAndRefused*` | |
| Réservation refusée | Client et parking ; app, SMS, e-mail | Fait (parking ajouté ici) | `s13_2_acceptedAndRefused*` | |
| Réservation expirée sans réponse | Client et parking ; app, SMS, e-mail | Fait (parking ajouté ici) | `s13_2_anExpiryWithoutAnswer*` | Une réservation jamais payée expire sans message : le parking ne l'a jamais vue |
| Réservation annulée | Client et parking ; app, SMS, e-mail | Fait (parking ajouté ici quand il annule) | `s13_2_anOnlinePaymentThenItsRefund*`, `ParkingManagerIT.r13_2_managersAreToldWhenAClientCancels` | |
| Rappel la veille et 2 h avant le retour | Client ; app, SMS | Fait | `s13_2_theClientIsRemindedOnce*` | |
| Paiement en ligne reçu | Client et parking ; app, e-mail | Fait (ajouté ici) | `s13_2_anOnlinePaymentThenItsRefund*` | |
| Remboursement | Client et parking ; app, e-mail | Fait (parking ajouté ici) | `s13_2_anOnlinePaymentThenItsRefund*` | Le client reçoit aussi un SMS |
| Espèces : demande de confirmation | Client ; app, SMS | Fait | `DirectPaymentIT` (`CASH_CONFIRMATION_REQUESTED`) | |
| Nouvelle commission espèces due | Propriétaire ; app, SMS, e-mail | Fait | `DirectPaymentIT` (`COMMISSION_DUE`) | |
| Relance J+7 | Propriétaire ; app, SMS, e-mail | Fait | `s13_2_aCashCommissionStillDueAfterSevenDays*` | |
| Blocage des espèces | Propriétaire ; app, SMS, e-mail | Absent | aucune | Le blocage lui-même est au **lot 5** (16.1) |
| Règlement enregistré | Propriétaire ; app, e-mail | Fait | `SettlementIT` (`SETTLEMENT_RECORDED`) | |

### Corrigé pendant cette vérification

- « Nouvelle réservation à confirmer » n'existait pas.
- Le parking ne recevait rien pour une réservation confirmée, acceptée, refusée, expirée ou annulée par lui, ni pour
  un paiement en ligne reçu ou un remboursement ; le client ne recevait rien à la confirmation automatique.
- Les notifications de paiement envoyaient le client vers `/espace/reservations`, l'espace de l'établissement.
- « Mes réservations » n'avait pas les onglets par statut de F-CLI-25.

### Placement décidé (16/12/2026)

Le lot 3 n'est pas terminé : il se finit avant de reprendre le lot 4, en quatre étapes, avec un arrêt après chacune.
Il n'y a pas de 4.12 bis. Ce qui suit remplace la colonne « où le placer » des tableaux ci-dessus et la proposition
plus bas.

| Étape | Contenu | État |
| --- | --- | --- |
| 3.15 Identité | Dépôt des pièces par le client (réservation sans chauffeur et « Mon compte »), validation par l'administrateur, validation au guichet (F-CLI-05, F-ADM-12, RG-14) | Faite, validée le 16/12 |
| 3.16 Administration | F-ADM-31 (en pourcentage), F-ADM-50, F-ADM-53, F-ADM-30 avec filtres et export CSV, F-ADM-01 | Faite, validée le 16/12 |
| 3.17 Établissement | F-PRO-15, F-PRO-60, F-PRO-30 (filtres et vue calendrier) | Faite, validée le 17/12 |
| 3.18 Argent | F-CLI-50, reçus PDF avec OpenPDF (F-CLI-24, F-PRO-34), F-PRO-61 avec commission et net en CSV et PDF, justificatifs de règlement (F-PRO-63, F-ADM-33) avec, sur la fiche d'un règlement, la liste des transactions qu'il a soldées (pas de choix : un règlement solde tout ce qui est ouvert), date de l'encaissement modifiable (F-PRO-34 : aujourd'hui par défaut, ni dans le futur ni avant la création de la réservation), alerte « terminée sans encaissement sous 24 h » (8.5). La 4.6 réutilisera ces PDF | Faite le 17/12, à vérifier |

Preuves de la 3.15 : `IdentityIT` (`f_cli05_anEstablishmentValidatesAtTheCounterEvenWhenTheClientUploadedNothing`,
`f_adm12_aCounterCheckLeavesTheUploadedPiecesToTheAdministrator`,
`rg14_theCounterRefusesALicenseExpiringBeforeTheEndAndAReservationNotConfirmed`) et le parcours `lot2.e2e.ts`, qui va
jusqu'à « Véhicule remis » par les deux voies.

Preuves de la 3.16 :

| Fonctionnalité | Test |
| --- | --- |
| F-ADM-01 indicateurs | `AdminOverviewIT.fAdm01_*`, parcours « Administration » de `lot3.e2e.ts` |
| F-ADM-30 transactions, filtres, export CSV | `AdminOverviewIT.fAdm30_*`, `csv.spec.ts`, même parcours |
| F-ADM-31 taux en pourcentage | `percent.spec.ts`, même parcours (taux programmé puis retiré) |
| F-ADM-50 paramètres | `AdminOverviewIT.fAdm50_*`, même parcours |
| F-ADM-53 journal d'audit | `AdminOverviewIT.fAdm53_aSettingChangeShowsWhoBeforeAndAfter`, même parcours |
| 9.3 barème d'annulation figé à la réservation | `CancellationIT.r9_3_anEstablishmentChangingItsPolicyDoesNotChangeTheTermsOfAPaidReservation`, `CancellationIT.fAdm50_changingACancellationSettingDoesNotChangeTheTermsOfAPaidReservation` |

### Ce qui est figé à la réservation (vérifié avant la 3.17)

Chaque test crée la réservation, change la valeur ensuite, puis contrôle que la réservation n'a pas bougé.

| Valeur | Avant vérification | Test (`FrozenTermsIT`) |
| --- | --- | --- |
| Acompte exigé en mode mixte | Déjà figé | `r8_1_theDepositOfAMixedReservationDoesNotFollowThePolicy` |
| Prix | Déjà figé | `r8_2_thePriceOfAReservationDoesNotFollowTheListing` |
| Options | Déjà figées | `fCli21_theOptionsOfAReservationDoNotFollowTheListing` |
| Frais de service | Déjà figés | `r8_2_theServiceFeeOfAReservationDoesNotFollowTheRate` |
| Âge minimum (RG-14) | Contrôlé à la création, jamais rejoué | `rg14_raisingTheMinimumAgeDoesNotTouchAnExistingReservation` |
| Ancienneté du permis (RG-14) | Contrôlée à la création, jamais rejouée | `rg14_raisingTheLicenseSeniorityDoesNotTouchAnExistingReservation` |
| Confirmation automatique ou manuelle | **Non figée** : lue au moment du paiement. Corrigé (colonne `auto_confirm`, migration V40) | `fPro05_*` (automatique, manuelle, réglage par défaut, paiement arrivé après expiration) |

La V40 remplit les réservations existantes avec la valeur en vigueur le jour de la migration : l'ancienne n'a jamais
été enregistrée.

Preuves de la 3.17 :

| Fonctionnalité | Test |
| --- | --- |
| F-PRO-15 maintenance, conflit avec liens vers les réservations | `OwnerOverviewIT.fPro15_*`, fin du parcours `lot2.e2e.ts` |
| F-PRO-30 filtres, planning semaine et jour sur téléphone (390 px) | `OwnerOverviewIT.fPro30_*`, `planning-days.spec.ts`, même parcours |
| F-PRO-60 tableau de bord, sans chiffre d'affaires pour le gestionnaire | `OwnerOverviewIT.fPro60_*`, `lot2.e2e.ts` (propriétaire), `lot4.e2e.ts` (gestionnaire) |

F-PRO-60 cite aussi les « avis récents » : reporté au lot 4, avec les avis, avec accord (17/12).

À noter dans le tableau de clôture :

- **Agrégateur de paiement réel** : reporté avec accord (16/12), avant la mise en production.
- **F-ADM-30** : export en CSV sans fichier Excel, accepté (16/12).

### Placement proposé pour le reste (remplacé par la décision ci-dessus)

1. **3.15, avant la 4.2** : écrans d'identité (F-CLI-05, F-ADM-12, validation au guichet). Seul manque qui bloque un
   parcours : sans eux, aucune location sans chauffeur ne peut être remise.
2. **4.6** : reçus PDF (F-CLI-24, F-CLI-50, F-PRO-34, 8.4), relevé avec commission et net (F-PRO-61), justificatifs
   des règlements (F-PRO-63, F-ADM-33). Même outil OpenPDF et mêmes fichiers joints.
3. **4.7** : alerte « terminée sans encaissement » (8.5).
4. **4.12 bis, nouvelle étape avant la clôture** : tableaux de bord (F-PRO-60, F-ADM-01) et écrans d'administration
   manquants (F-ADM-30, 31, 50, 53).
5. **Lot 5** : écran de maintenance (F-PRO-15), filtres et vue calendrier du parc (F-PRO-30).
6. **Avant la mise en production** : agrégateur réel.

### Heures limites enregistrées sur la réservation (décision du 17/12/2026)

Chaque compte à rebours enregistre son heure limite sur la réservation quand il démarre (migration V41). Les tâches
planifiées lisent ces heures, jamais les réglages : un changement de réglage ne vaut que pour la suite. Les
réservations existantes ont reçu l'heure calculée avec le réglage du jour de la migration. Le client et
l'établissement voient l'heure limite quand elle les concerne (`pm-deadlines`).

| Délai | Démarre quand | Test (`ReservationDeadlinesIT`) |
| --- | --- | --- |
| Réponse de l'établissement (RG-18, `rental.confirmation_hours`) | Au paiement ou à la demande | `rg18_theEstablishmentKeepsTheAnswerDelayItWasGiven` |
| Non-présentation (8.4, `rental.no_show_delay_minutes`) | À la confirmation, y compris automatique | `r8_4_theNoShowTimeIsTheOneRecordedAtConfirmation`, `r8_4_aReservationConfirmedAtOnceGetsItsNoShowTimeToo` |
| Confirmation par le client (8.4, `payment.client_confirmation_hours`) | À l'encaissement | `r8_4_theClientKeepsTheAnswerDelayHeWasGiven` |
| Déblocage des fonds (8.7, `payment.auto_release_hours`) | À « Véhicule remis » | `r8_7_theAutomaticReleaseTimeIsTheOneRecordedAtHandover` |
| Seuil des locations longues (`payment.long_rental_days`) | À « Véhicule remis » | `r8_7_theThresholdOfALongRentalIsTheOneInForceAtHandover`, `r8_7_loweringTheThresholdDoesNotMakeARunningRentalLong` |
| Part et heure de la première libération | À « Véhicule remis » | `r8_7_theTimeOfTheFirstReleaseIsTheOneRecordedAtHandover`, `r8_7_theShareOfTheFirstReleaseIsTheOneRecordedAtHandover` |
| Alerte « terminée sans encaissement » (8.5, `payment.uncollected_alert_hours`) | À « Véhicule rendu » | `r8_5_aRentalFinishedWithoutCashRaisesAnAlertAtTheRecordedTime`, `r8_5_aRentalCollectedInTimeRaisesNothing` |
| Réservations existantes | Migration | `v41_existingReservationsReceiveTheTimeComputedWithTheCurrentSetting` |

Un ancien test a été retiré : `DirectPaymentIT.r8_4_theWindowOfAutomaticConfirmationComesFromTheSettings` affirmait
que le réglage lu au moment de la tâche s'applique aux réservations en cours, exactement l'inverse de la décision. Le
test de remplacement est `r8_4_theClientKeepsTheAnswerDelayHeWasGiven`. Aucun montant attendu n'a été modifié.

### Tableau de bord (F-PRO-60), décision du 17/12/2026

Deux chiffres : « Encaissé ce mois » (espèces reçues plus part conservée des paiements en ligne, hors frais de
service, avant commission) et « Après commission » (calculé par réservation au taux figé). Propriétaire seulement.
Tests : `OwnerOverviewIT.fPro60_*` (134 000 après commission, absence pour le gestionnaire), `lot2.e2e.ts`,
`lot4.e2e.ts`.

Preuves de la 3.18 :

| Fonctionnalité | Test |
| --- | --- |
| F-PRO-34 date d'encaissement (aujourd'hui par défaut, ni future ni avant la réservation) | `MoneyDocumentsIT.fPro34_*` (4 tests), `lot2.e2e.ts` |
| 8.5 encaissement tardif après « Véhicule rendu », commission due ou ajustée en mixte | `MoneyDocumentsIT.r8_5_*`, `owner-reservations.spec.ts` |
| 8.5 alerte « terminée sans encaissement sous 24 h » | `ReservationDeadlinesIT.r8_5_*`, `AdminAlertIT` |
| F-CLI-24 reçu PDF du client | `MoneyDocumentsIT.fCli24_*`, `lot2.e2e.ts` (téléchargement) |
| F-PRO-34 reçu PDF de l'établissement | `MoneyDocumentsIT.fPro34_theEstablishmentDownloadsTheReceiptOfACashPayment` |
| F-CLI-50 historique | `MoneyDocumentsIT.fCli50_*` (3 tests), `lot2.e2e.ts` |
| F-PRO-61 relevé avec commission et net, CSV et PDF | `MoneyDocumentsIT.fPro61_*` (3 tests), `lot2.e2e.ts` (PDF) |
| F-ADM-33 transactions soldées sur la fiche, justificatifs privés | `MoneyDocumentsIT.fAdm33_*`, `lot2.e2e.ts` |
| F-PRO-63 fiche et justificatifs côté propriétaire, cloisonnement | `MoneyDocumentsIT.fPro63_*`, `OwnerRoutesAccessIT`, `lot2.e2e.ts` |

Écart corrigé en chemin : après « Véhicule rendu », l'établissement ne pouvait plus enregistrer d'espèces, ce qui
rendait l'alerte 8.5 sans issue. L'encaissement tardif est maintenant possible (commission due, ou ajustée en mixte).

## Tableau de clôture du lot 3 (17/12/2026)

Établi en relisant le code et les tests. **Fait** : utilisable et prouvé. **Reporté** : avec votre accord, daté.

### Fonctionnalités (ligne du lot 3, 16.1)

| Réf. | État | Preuve | Remarque |
| --- | --- | --- | --- |
| F-CLI-05 | Fait | `IdentityIT.f_cli05_*`, `lot2.e2e.ts` | 3.15 |
| F-CLI-20 | Fait | `MaintenanceApiIT.f_cli20_*`, `availability-calendar.spec.ts` | |
| F-CLI-21 | Fait | `PricingServiceTest.f_cli21_*` | Km supplémentaire facturé au retour : RG-16, lot 5 |
| F-CLI-22 | Fait | `ReservationListIT.f_cli22_*`, `PricingServiceTest.f_cli22_*` | |
| F-CLI-23 | Fait avec le faux agrégateur | `ReservationListIT.f_cli23_*`, `DirectPaymentIT` | Agrégateur réel **reporté** (16/12) |
| F-CLI-24 | Fait | `MoneyDocumentsIT.fCli24_*`, `NotificationIT.s13_2_anAutomaticConfirmation*` | Reçu PDF ajouté en 3.18 |
| F-CLI-25 | Fait | `reservation-list.spec.ts`, `ReservationListIT.f_cli27_*` | |
| F-CLI-26 | Fait | `CancellationIT`, `CancellationScaleTest` | |
| F-CLI-50 | Fait | `MoneyDocumentsIT.fCli50_*` | 3.18 |
| F-CLI-55 | Fait | `NotificationIT` | |
| F-PRO-05 | Fait | `ListingIT`, `DirectPaymentIT.f_pro05_*`, `FrozenTermsIT.fPro05_*` | |
| F-PRO-06 | Fait | `FundsReleaseIT.f_pro06_*` | |
| F-PRO-15 | Fait | `OwnerOverviewIT.fPro15_*`, `lot2.e2e.ts` | 3.17 |
| F-PRO-30 | Fait | `OwnerOverviewIT.fPro30_*`, `planning-days.spec.ts` | 3.17 |
| F-PRO-31 | Fait | `DirectPaymentIT.f_pro31_*`, `rg18_*` | |
| F-PRO-34 | Fait | `MoneyDocumentsIT.fPro34_*`, `DirectPaymentIT.s16_4_*` | Date et reçu en 3.18 |
| F-PRO-60 | Fait, sauf « avis récents » **reporté au lot 4** (17/12) | `OwnerOverviewIT.fPro60_*` | |
| F-PRO-61 | Fait | `MoneyDocumentsIT.fPro61_*` | CSV et PDF |
| F-PRO-62 | Fait | `SettlementIT`, `FundsReleaseIT` | |
| F-PRO-63 | Fait | `SettlementIT`, `MoneyDocumentsIT.fPro63_*` | Justificatifs en 3.18 |
| F-ADM-01 | Fait | `AdminOverviewIT.fAdm01_*`, `lot3.e2e.ts` | 3.16 |
| F-ADM-12 | Fait | `IdentityIT.f_adm12_*` | 3.15 |
| F-ADM-30 | Fait, export CSV sans fichier Excel (**accepté** 16/12) | `AdminOverviewIT.fAdm30_*`, `csv.spec.ts` | |
| F-ADM-31 | Fait | `CommissionRateIT.f_adm31_*`, `percent.spec.ts` | |
| F-ADM-32 | Fait | `FundsReleaseIT.f_adm32_*` | |
| F-ADM-33 | Fait | `SettlementIT.f_adm33_*`, `MoneyDocumentsIT.fAdm33_*` | Pas de choix des transactions : un règlement solde tout ce qui est ouvert (décision du 16/12) ; la fiche liste ce qu'il a soldé |
| F-ADM-34 | Fait | `SettlementIT.s16_4_*` | |
| F-ADM-36 | Fait | `CancellationIT.f_adm36_*` | |
| F-ADM-50 | Fait | `AdminOverviewIT.fAdm50_*`, `lot3.e2e.ts` | 3.16 |
| F-ADM-53 | Fait | `AdminOverviewIT.fAdm53_*`, `lot3.e2e.ts` | 3.16 |

### Contenu, critères et règles

| Réf. | État | Preuve | Remarque |
| --- | --- | --- | --- |
| Critère : 3 cas de 8.3 | Fait | `FundsReleaseIT.s8_3_*`, `CommissionCalculatorTest.sec8_3_*` | |
| Critère : pas de double réservation | Fait | `ReservationCalendarIT.rg10_nSimultaneousReservations*` | |
| Contenu : agrégateur réel | **Reporté** avant la mise en production (accord 16/12) | `MockPaymentGateway` seulement | Choix du prestataire et compte marchand à fournir |
| Contenu : tableaux de bord | Fait | F-PRO-60, F-ADM-01 | Avis récents : lot 4 |
| RG-10, RG-11, RG-12, RG-13 | Fait | `ReservationCalendarIT`, `PricingServiceTest` | Tarif saisonnier : lot 6 |
| RG-14 | Fait | `ReservationDriverIT.rg14_*`, `FrozenTermsIT.rg14_*` | |
| RG-18 | Fait | `DirectPaymentIT.rg18_*`, `ReservationDeadlinesIT.rg18_*` | |
| RG-20, RG-21, RG-22 | Fait | `CancellationIT`, `FundsReleaseIT.rg21_*` | |
| RG-15 à 17 | Hors lot 3 | | Check-out : lot 5 (16.1) |
| 8.4 | Fait | `DirectPaymentIT.r8_4_*`, `ReservationDeadlinesIT`, `AdminAlertIT` | Litige formel : lot 5 |
| 8.5 | Fait | `ReservationDeadlinesIT.r8_5_*`, `MoneyDocumentsIT.r8_5_*` | Cas croisés et fraude sur les ventes : 4.7 |
| 8.6 | Fait | `PaymentIT.sec07_*`, `r8_6_*` | |
| 8.7 | Fait | `FundsReleaseIT.s8_7_*`, `ReservationDeadlinesIT.r8_7_*` | Vente : 4.6 |

### Notifications (13.2)

| Événement | État | Preuve |
| --- | --- | --- |
| Nouvelle réservation à confirmer | Fait | `NotificationIT.s13_2_aReservationToConfirmIsAnnounced*` |
| Confirmée, refusée, expirée, annulée | Fait | `NotificationIT.s13_2_*` |
| Rappel la veille et 2 h avant le retour | Fait | `NotificationIT.s13_2_theClientIsRemindedOnce*` |
| Paiement en ligne reçu, remboursement | Fait | `NotificationIT.s13_2_anOnlinePaymentThenItsRefund*` |
| Espèces : demande de confirmation | Fait | `DirectPaymentIT` |
| Nouvelle commission espèces due, relance J+7 | Fait | `DirectPaymentIT`, `NotificationIT.s13_2_aCashCommission*` |
| Blocage des espèces | **Absent** : le blocage lui-même est au lot 5 (ligne 16.1 du lot 5) | aucune |
| Règlement enregistré | Fait | `SettlementIT` |

### Ce qui n'est pas « Fait » (reports validés le 17/12/2026)

1. Agrégateur réel, F-ADM-30 sans Excel, avis récents : déjà acceptés.
2. **Blocage des espèces** (13.2) : le cahier le place au lot 5. À confirmer.
3. RG-15 à 17 : au check-out, lot 5.
