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
