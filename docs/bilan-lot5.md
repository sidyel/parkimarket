# Lot 5 – Opérations : plan, décisions et état

Ligne du lot (16.1) : état des lieux check-in/check-out, caution, frais supplémentaires, places de parking, QR code,
réservation au guichet, litiges, alertes d'expiration, relances et blocage des espèces.
F-CLI-28, 40 à 43, 54 ; F-PRO-13, 32, 33, 35, 36, 50 à 53 ; F-ADM-35, 40, 41.
**Terminé quand** : une location va de la réservation au check-out avec retenue sur caution, et un litige est
tranché, prouvés par des tests automatiques et un parcours Playwright. Puis tableau de clôture (CLAUDE.md, point 6).

Les écrans du gestionnaire (check-in, check-out, scan, encaissement) sont pensés pour le téléphone d'abord (ENF-04).

## Plan validé le 19/12/2026 (corrigé)

| Étape | Contenu | Règles et fonctionnalités |
| --- | --- | --- |
| **5.1** | État des lieux au départ (check-in) : photos (6 au moins), kilométrage, carburant, remarques, signature du client | F-PRO-32, F-CLI-28, 10.3 |
| **5.2** | Caution : montant, encaissement, restitution totale ou partielle ; jamais dans la commission | 8.2, 10.3 |
| **5.3** | État des lieux au retour (check-out) et frais : retard, km, carburant, dégâts ; calcul dans `PricingService` | F-PRO-33, RG-15 à 17 |
| **5.4** | Litiges : ouverture, pièces, lecture admin, décision | F-CLI-54, F-ADM-40, F-ADM-41, 9.6, 13.2 |
| **5.5** | Réservation au guichet et QR code de location | F-PRO-35, F-CLI-43, F-PRO-36 |
| **5.6** | Reportés du lot 3 : (a) annulation après encaissement en direct ; (b) mode mixte, commission et reversement recalculés si une commission est annulée après la libération de l'acompte | RG-21, RG-22 |
| **5.7** | Alertes d'expiration des documents du véhicule (J-30, J-7, annonce suspendue si l'assurance est expirée) | F-PRO-13, 13.2 |
| **5.8** | Relances et blocage des espèces, notification « Blocage des espèces » | F-ADM-35, 13.2 |
| **5.9** | Places : zones, places, tarifs, plan d'occupation | F-PRO-50 à 52, 10.2 |
| **5.10** | Réservation de place et abonnement mensuel avec rappel | F-CLI-40 à 42, 8.7 |
| **5.11** | QR code des places, entrées et sorties, dépassement facturé | F-CLI-43, F-PRO-36, F-PRO-53 |
| **5.12** | Clôture : parcours Playwright et tableau de vérification | |
| **5.15** | Ajoutée à la validation du 23/12/2026 : locations restées `CONFIRMEE` après la fin prévue (alerte, décision de l'administrateur, annulation fermée au client) | 9.6, RG-21, RG-22 |
| **5.14** | Ajoutée à la validation du 23/12/2026 : annulation d'une location avec libération de la part gardée (RG-21), absence du client (8.4) avec contestation, alerte du webhook, lecture des paiements et réponse du client quand un module est coupé | RG-21, RG-22, 8.4, SEC-07, 9.7 |
| **5.13** | Ajoutée à la validation du 22/12/2026 : parcours Playwright de location, annulation d'une place au mois (barème SOUPLE), règle montrée avant le paiement | F-CLI-41, F-CLI-42, RG-21, RG-22, RG-17 |

**Changements par rapport au plan proposé** (19/12/2026)

1. L'ancien point 5.6 (c), écran de maintenance et vue calendrier, **est retiré** : déjà fait en 3.17 (route
   `vehicules/:id/maintenance`, `owner-planning.ts`, `OwnerOverviewIT.fPro15_*`, `fPro30_*`, `planning-days.spec.ts`).
2. Litiges (5.4) : ouverture jusqu'à 72 h après le retour (réglage). Le litige bloque les reversements non encore réglés
   de cette réservation. Si le reversement est déjà réglé, le montant décidé devient une dette de l'établissement,
   déduite au règlement suivant. Un test pour chaque cas.
3. Frais du retour (5.3) : retenus sur la caution ou payés en espèces → commission `DUE_PAR_PROPRIETAIRE` ; payés en
   ligne → commission retenue. Les dégâts restent hors commission (RG-17). Sans prix par huitième réglé par
   l'établissement, pas de frais de carburant. Un test par mode de règlement.
4. Signature de l'état des lieux : non bloquante, badge « Non signé ». Le client peut signer plus tard depuis son
   téléphone, dans les 24 h (réglage).
5. Plan d'occupation : grille colorée rafraîchie toutes les 30 s.
6. Les alertes d'expiration et le blocage des espèces passent avant les places. Un établissement bloqué garde ses
   réservations en espèces déjà confirmées ; seules les nouvelles sont refusées.
7. Photos des états des lieux : réduites dans le navigateur, stockées en privé dans Cloudinary
   (`parkimarket/etats-des-lieux/{reservationId}/`), visibles par le client, l'établissement et l'admin.

## Les dix choix par défaut (validés le 19/12/2026)

1. Carburant : échelle de 0 à 8 (huitièmes).
2. Caution : montant par défaut de l'annonce ; une caution à 0 supprime l'étape.
3. Retard (RG-15) : tolérance de 59 min, puis 1/8 du prix par jour par heure entamée, plafonné à un jour par tranche de
   24 h ; paramètres dans `settings`.
4. Carburant manquant : écart de niveau × un prix par huitième fixé par l'établissement.
5. Dégâts : montant saisi par l'établissement, hors commission.
6. Retenue sur la caution : plafonnée à la caution ; le reste est dû en espèces ou en ligne.
7. Litige sur une location : statut `EN_LITIGE`, fonds bloqués ; la décision rend `TERMINEE`.
8. Blocage des espèces : 200 000 FCFA ou 30 jours, réglables.
9. Places : pas de drapeau de module ; même verrou d'exclusion que pour les véhicules.
10. QR code : jeton opaque en base, jamais l'identifiant de la réservation.

## Champs obligatoires du lot (règle de simplicité)

| Écran | Obligatoire | Règle | Tout le reste |
| --- | --- | --- | --- |
| Check-in | 6 photos au moins, kilométrage, niveau de carburant | F-PRO-32 ; RG-16 et RG-17 | remarques, dommages, signature |
| Check-out | kilométrage, niveau de carburant | RG-16, RG-17 | photos, dommages, remarques |
| Caution | aucun champ : « Caution reçue » | 8.2 | |
| Litige | motif, description | F-CLI-54 | pièces jointes |
| Décision d'un litige | motif | F-ADM-40 | |
| Place | numéro, type, taille, un tarif | F-PRO-50, 51 | zone (« Principale » par défaut) |
| Réservation de place | immatriculation | F-CLI-41 | |

## État

| Étape | État |
| --- | --- |
| 5.1 | Fait, en attente de votre validation |
| 5.2 | Fait (`DepositIT`) |
| 5.3 | Fait (`CheckOutIT`, `ReturnFeesTest`) |
| 5.4 | Fait (`DisputeIT`) |
| 5.5 | Fait (`CounterIT`) |
| Corrections 1 à 6 (validation du 20/12/2026) | Faites (voir plus bas) |
| 5.6 | Fait (`CashCancellationIT`, `AdminAlertIT`) |
| 5.7 | Fait (`DocumentExpiryIT`) |
| 5.8 | Fait (`CashBlockIT`) |
| 5.9 | Fait (`SpotIT`) |
| 5.10 | Fait (`SpotBookingIT`) |
| 5.11 | Fait (`SpotAccessIT`, `SpotAccessServiceTest`, parcours `lot5.e2e.ts`) |
| 5.12 | Fait (tableau ci-dessous, parcours `lot5.e2e.ts`) |
| 5.13 (validation du 22/12/2026) | Fait (`SpotCancellationIT`, `SpotCancellationTermsTest`, parcours `lot5-location.e2e.ts`) |
| Lot 5, validation de l'utilisateur | Lot 5 (5.1 à 5.15) validé le 23/12/2026 après essais à la main ; les deux points à confirmer de la 5.15 sont validés |
| 6.0 (report du lot 5, 23/12/2026) | Fait (`SpotUncollectedIT`, `UnfinishedRentalIT`) |
| 5.15 (validation du 23/12/2026) | Fait (`UnfinishedRentalIT`, `reservation-detail.spec.ts`) |
| 5.14 (validation du 23/12/2026) | Fait (`CancellationIT`, `NoShowIT`, `PaymentIT`, `DirectPaymentIT`, `MoneyDocumentsIT`) |

## 5.1 État des lieux au départ (F-PRO-32, F-CLI-28, 10.3)

- **Base** : `V52__inspections.sql` (états des lieux, photos, réglages `inspection.min_photos` 6, `inspection.max_photos` 20, `inspection.signature_hours` 24).
- **Écran de l'établissement** (téléphone d'abord) : « Véhicule remis » ouvre `/espace/reservations/:id/remise` : kilométrage, carburant 0 à 8, 6 photos au moins (réduites dans le navigateur), dommages et remarques facultatifs. Valider remet le véhicule (RG-14 comprise) et prévient le client.
- **Photos privées** dans Cloudinary, dossier `parkimarket/etats-des-lieux/{reservationId}/`, vues par le client, l'établissement et l'admin.
- **Signature non bloquante** : badge « Non signé » ; le client signe plus tard depuis son téléphone (case + code SMS) dans les 24 h (réglage). Une location suit son cours sans signature.
- **Tests** : `InspectionIT` (7 : remise avec photos privées, 6 photos obligatoires et rien ne change sans elles, RG-14, accès étranger, signature par SMS, délai dépassé, signature non bloquante), `OwnerRoutesAccessIT` (nouvelles routes classées), 3 specs Vitest (check-in, vue client, liste), parcours Playwright du lot 2 adapté (la remise passe par l'état des lieux).

**Choix à valider**
1. L'ancienne route `POST /owner/reservations/{id}/handover` reste en place (les tests existants et l'API l'utilisent) : par l'API, un établissement peut donc encore remettre sans état des lieux. L'écran, lui, passe toujours par le check-in. Rendre le check-in obligatoire côté API demanderait de retirer cette route et de réécrire les tests qui s'en servent.
2. Les photos du client ne sont pas demandées à la signature : il signe ce que l'établissement a saisi.

**Tests à la main** : réserver, payer, valider l'identité, ouvrir « Véhicule remis », ajouter 6 photos depuis un téléphone, valider ; côté client, ouvrir la réservation, voir le constat « Non signé », recevoir le code (dans les logs en dev), signer.

## 5.1 bis : compléments validés le 19/12/2026

- La route `POST /owner/reservations/{id}/handover` répond désormais 409 `INSPECTION_REQUIRED` (après le contrôle d'appartenance) : la remise passe seulement par `check-in`. Les tests qui s'en servaient utilisent l'assistant `MoneyIT.checkIn(...)` (6 photos) ; aucun montant attendu n'a changé.
- Le client peut, en signant, laisser un commentaire de désaccord (`comment`, 1000 caractères) et ajouter ses propres photos (`POST /me/reservations/{id}/inspections/{type}/client-photos`, 10 au plus, même stockage privé). L'établissement les voit (bouton « État des lieux » de la liste des réservations) ; l'admin les lira dans le dossier du litige (5.4). Migration `V53`.

## 5.2 Caution (8.2, F-PRO-32, F-PRO-33)

**Plan**
- `V54__deposit.sql` : `deposit_received_at`, `deposit_settled_at`, `deposit_withheld` (jamais plus que la caution) sur `reservations`.
- Domaine : `Reservation.receiveDeposit` (CONFIRMEE ou EN_COURS, caution > 0, une seule fois) et `settleDeposit(retenue)` (PERCUE → RENDUE ou RETENUE_PARTIELLE ; retenue ≤ caution). Aucune écriture dans `payments`, `commissions` ni `payouts`.
- API : `POST /owner/reservations/{id}/deposit-received`, `.../deposit-returned` ; `check-in` accepte `depositReceived`. Le client voit l'état de la caution et reçoit « Caution rendue ».
- Écran : boutons « Caution reçue » et « Caution rendue » dans la liste des réservations, case facultative au check-in (seulement s'il y a une caution).
- Champ obligatoire : aucun.
- Tests : `DepositIT` (3), `OwnerRoutesAccessIT`, specs Vitest de la liste et du check-in.

## 5.3 Retour et frais (F-PRO-33, RG-15 à RG-17)

**Plan**
- `PricingService.returnFees(...)` pur et testé à 100 % : retard (RG-15), kilométrage (RG-16), carburant, dégâts.
- Conditions figées à la création de la réservation : prix par jour, km inclus par jour, prix du km supplémentaire, prix par huitième de carburant (nouveau champ de la politique de l'établissement). Tolérance (59 min) et fraction horaire (1/8) dans `settings`.
- `POST /owner/reservations/{id}/check-out` : kilométrage et carburant obligatoires ; photos, dommages, montant des dégâts, remarques, mode de règlement des frais facultatifs. Le constat de retour est un `Inspection` de type RETOUR (même signature client).
- Règlement des frais : `CAUTION` (retenue ≤ caution ; le surplus est dû en espèces), `ESPECES`, `EN_LIGNE` (paiement `FRAIS` du client, commission retenue sur ce paiement). Retenue sur la caution ou espèces : commission `DUE_PAR_PROPRIETAIRE` sur les frais hors dégâts. Dégâts : jamais de commission.
- Le geste `/return` reste pour un retour rapide sans constat.

## 5.4 Litiges de location (F-CLI-54, F-ADM-40, F-ADM-41)

**Plan**
- `V56__rental_disputes.sql` : `rental_disputes` (motif, description, version de l'autre partie, décision, dette), `rental_dispute_files` (pièces privées par auteur), statuts de reversement `BLOQUE` et `ANNULE`, commission de type `DETTE`, réglages `dispute.rental_window_hours` (72) et `dispute.max_files`.
- Ouverture par le client ou l'établissement pendant la location ou jusqu'à 72 h (réglage) après le retour ; motif et description obligatoires (seule règle : F-CLI-54), pièces facultatives. Un seul litige ouvert par réservation. La réservation passe à `EN_LITIGE` (9.6), les reversements pas encore réglés passent à `BLOQUE`, la libération des fonds attend.
- Décision de l'administrateur par le mécanisme de 4.13 (`AlertDecision`, alerte `RENTAL_DISPUTE`, motif obligatoire) : remboursement total, partiel (montant obligatoire), retenue sur caution (montant obligatoire, noté sans mouvement d'argent) ou rejet. La réservation redevient `TERMINEE`.
- Si l'établissement a déjà été payé : le trop-perçu (`FundsReleaseService.overpaid`) est d'abord retiré du reversement bloqué, le reste devient une commission `DETTE` due par le propriétaire, déduite au règlement suivant.
- Dossier admin : `GET /admin/reservations/{id}/dispute-file` (deux versions, états des lieux avec désaccord et photos du client, frais) et `GET /admin/reservations/{id}/conversation` (F-ADM-41).
- Écrans : bloc « Litige » côté client et côté établissement, dossier dans les alertes de l'administrateur.

**Fait** (test qui le prouve) : ouverture et blocage (`DisputeIT.fCli54_aClientOpens…`), champs obligatoires, délai réglable, litige pendant la location, accès (`sec_otherPeople…`, `OwnerRoutesAccessIT`), réponse unique et dossier admin, motif obligatoire, rejet, remboursement partiel, total, dette après règlement, retenue de caution. Vitest : `reservation-disputes.spec.ts`, `dispute-file.spec.ts`, `alerts.spec.ts`.

**Choix sans vous** : la commission déjà retenue n'est pas recalculée sur le montant remboursé (le reversement est recalculé sur ce qui reste, mais la commission déjà retenue est gardée) ; la retenue sur caution est seulement notée et notifiée (la caution n'est jamais chez la plateforme) ; le litige ouvert pendant la location empêche « Véhicule rendu » jusqu'à la décision ; l'admin lit la conversation avec les numéros masqués comme les parties.

## 5.5 Réservation au guichet et QR code (F-PRO-35, F-CLI-43, F-PRO-36)

**Plan**
- `V57__counter_and_qr.sql` : `reservations.counter_by` et `reservations.qr_token` (index unique partiel).
- `POST /owner/reservations/counter` : seuls le téléphone du client et l'annonce sont obligatoires (avec la période, préremplie). Sans compte pour ce numéro, un compte minimal est créé (nom facultatif, mot de passe inconnu de tous, téléphone non prouvé). Le client reçoit un SMS avec sa référence et un lien d'activation (`/mot-de-passe-oublie?telephone=…`) : aucun code à saisir au guichet.
- La réservation est créée par `ReservationService.createAtCounter` : confirmée d'office, paiement direct (`ESPECES`), le début est ramené à maintenant, ni acompte exigé ni date de naissance et de permis (l'établissement a vu le client). Même contrôle de chevauchement (RG-10), même taux de commission figé : l'encaissement sur place crée la commission `DUE_PAR_PROPRIETAIRE` comme pour toute réservation.
- QR code : `GET /me/reservations/{id}/qr` (PNG), contenu `PKM-` plus un jeton opaque de 192 bits créé à la première demande, jamais l'identifiant de la réservation. `POST /owner/parkings/{id}/qr/scan` : réservé au personnel de cet établissement ; code inconnu ou d'un autre établissement donne le même 404. Une réservation confirmée ouvre la remise du véhicule (5.1).
- Écrans : « Guichet » (une étape), « Scanner » (appareil photo si le navigateur sait lire un QR code, sinon saisie du code), QR code dans le détail de la réservation du client.
- Champs obligatoires : téléphone du client et véhicule, seulement (identification du client pour le SMS et l'annonce louée).

**Fait** (test qui le prouve) : compte minimal et SMS (`CounterIT.fPro35_aClientWithoutAnAccount…`), client existant réutilisé et téléphone invalide (`…anExistingClientIsReused…`), calendrier bloqué et commission due (`…theCounterReservationBlocks…`), accès (`sec_onlyTheStaff…`, `OwnerRoutesAccessIT`), QR opaque et stable (`fCli43_…`), scan réservé au personnel de l'établissement (`fPro36_…`). Vitest : `owner-counter.spec.ts`, `owner-scan.spec.ts`.

**Partiel ou absent** : le scan par l'appareil photo repose sur `BarcodeDetector` (Chrome et Edge sur Android) ; ailleurs, la saisie du code. Le scan d'une place de parking (entrée et sortie) vient avec 5.11. Pas de limite de débit sur le scan (jeton de 192 bits, route authentifiée).

**Choix sans vous** : le lien d'activation ouvre « Mot de passe oublié » avec le téléphone prérempli (aucun nouveau mécanisme d'authentification) ; le SMS part vers le numéro saisi au guichet même s'il n'est pas prouvé (le client est présent) ; le nom du client par défaut est « Client ParkiMarket ».

**Tests manuels à faire** : réserver au guichet avec un numéro neuf puis suivre le lien reçu (SMS visible dans les journaux en développement) ; ouvrir le QR code d'une réservation confirmée sur un téléphone et le scanner depuis « Scanner » sur Chrome Android ; vérifier le refus avec le QR code d'un autre établissement.

## Corrections du 20/12/2026 (validation de 5.2 à 5.5)

1. **RG-21 après un remboursement de litige** : la commission est recalculée sur ce que l'établissement garde (`FundsReleaseService.recalculateRetained`). Retenue non réglée : une ligne d'ajustement négative la ramène à la cible. Déjà réglée : la différence devient un crédit de l'établissement (`commissionCredit` sur le litige, ligne `AJUSTEMENT` négative) imputé au règlement suivant. Remboursement total : la commission est annulée. Tests : `DisputeIT.rg21_*` (3).
2. **Litige ouvert pendant la location** : « Véhicule rendu » reste possible (`Reservation.returnDuringDispute`), le constat est enregistré, les fonds restent bloqués jusqu'à la décision. Test : `DisputeIT.fCli54_theReturnIsRecordedDuringADispute…`.
3. **`/return` fermé** : 409 `INSPECTION_REQUIRED`, comme `/handover` ; tous les tests passent par `check-out`.
4. **Conversation d'un litige** : lue sans masquage par l'admin, chaque lecture journalisée (`ADMIN_CONVERSATION_READ`). Test : `DisputeIT.fAdm41_theAdminReadsTheConversation…`.
5. **SMS du guichet** : référence et lien seulement. Test : `CounterIT.fPro35_theSmsCarriesOnlyTheReferenceAndTheActivationLink`.
6. **Favori instable (e2e)** : cause trouvée, deux courses au chargement de la page : (a) la liste des favoris reçue après le clic remettait le cœur à « non » ; (b) un clic avant la restauration de la connexion (cookie de session en cours de renouvellement) renvoyait vers la page de connexion alors que la personne était connectée. Corrigé dans `FavoriteButton` et `ReportButton` (attente de `AuthSession.ready`, drapeau `touched`), sans nouvelle tentative automatique. Vérifié : 6 exécutions sur 6. Tests : `favorite-button.spec.ts`. `.gitattributes` (`* text=auto eol=lf`) existait déjà ; `lot1.e2e.ts` remis à l'état du dépôt.

## 5.6 Reportés du lot 3 (RG-21, RG-22)

- (a) Annulation après encaissement en direct : seul l'établissement peut annuler. Le paiement en espèces est marqué rendu, la commission encore à régler est annulée, une commission déjà réglée devient un crédit (ligne négative), le client est prévenu et l'admin reçoit l'alerte `CASH_CANCELLED` (la plateforme ne voit pas l'argent rendu). Le client garde le 409 `CANCEL_AFTER_COLLECTION`. Tests : `CashCancellationIT` (4).
- (b) Mode mixte : une commission annulée après la libération de l'acompte recalcule la retenue et le reversement (`CashReceiptCancelled` puis `FundsReleaseService.rebalance`). Test : `AdminAlertIT.rg21_inMixedModeABalanceRejectedAfterTheReleaseRecalculates…`.

## 5.7 Alertes d'expiration (F-PRO-13, 13.2)

- Tâche `DocumentExpiryJob` (toutes les 6 h) : alerte au propriétaire (application et e-mail) à J-30 et J-7 avant l'expiration de l'assurance ou de la visite technique, une fois par seuil ; seuils dans `vehicle.document_alert_first_days` et `…second_days`.
- Assurance expirée : l'annonce de location passe à « Suspendue » (`suspended_for_insurance`) et ne peut pas être remise en ligne à la main ; une nouvelle assurance valable la remet en ligne. Visite technique expirée : alerte seulement. Véhicule sans document d'assurance : aucune suspension (les documents ne bloquent jamais).
- Migration `V59`. Tests : `DocumentExpiryIT` (5).

## 5.8 Relances et blocage des espèces (F-ADM-35, 13.2)

- Relance à J+7 : déjà faite (`ReservationReminderJob`). Blocage : `finance.cash_debt_max_amount` (200 000) et `finance.cash_debt_max_days` (30), déjà en base depuis le lot 3 ; ils sont réglables par l'admin.
- `CashBlockService.isBlocked` se recalcule à chaque réservation en direct ou mixte (et au guichet) : 409 `CASH_BLOCKED`. Les réservations en espèces déjà confirmées gardent leur encaissement. Le paiement en ligne n'est pas touché.
- `CashBlockJob` (30 min) et chaque règlement mettent à jour l'état (`cash_blocks`, V60) et envoient une seule fois « Blocage des espèces » (application, SMS, e-mail) puis « Paiement direct rétabli ». Le solde du propriétaire expose `cashBlocked` ; un message s'affiche sur « Finances ».
- Tests : `CashBlockIT` (4).

## 5.9 Places : zones, places, tarifs, plan d'occupation (F-PRO-50 à 52, 10.2)

- `parking_zones` (une zone « Principale » créée d'office, nom unique par établissement, suppression logique) et `parking_spots` (V61) : numéro unique par établissement, type, taille, tarifs à l'heure, au jour et au mois. Seul un tarif au moins est obligatoire (400 `PRICE_REQUIRED`) ; tout le reste est facultatif.
- Routes `/owner/parkings/{pid}/zones|spots|occupancy`, `/owner/zones/{zid}`, `/owner/spots/{sid}` et `/owner/spots/{sid}/status` ; le contrôle d'appartenance passe par `ParkingAccess`.
- Écran « Mes places » (`espace/places`) : plan LIBRE, RESERVEE, OCCUPEE, HORS_SERVICE, rafraîchi toutes les 30 s.
- Tests : `SpotIT` (6), `owner-spots.spec.ts`.

## 5.10 Réservation de place et abonnement mensuel (F-CLI-40 à 42, 8.7)

- Paiement d'une place : mêmes chemins qu'une location (en ligne, direct, mixte), commission « location de place » (`CommissionType.PLACE`) figée sur la réservation, contrainte d'exclusion PostgreSQL `ex_spot_bookings_no_overlap` (V62) en plus du contrôle applicatif (`RESERVATION_OVERLAP`, 409).
- Abonnement mensuel : rappel 3 jours avant l'échéance (réglage `spots.subscription_reminder_days`) ; le renouvellement est un nouveau paiement du client depuis le rappel ; sans paiement à l'échéance, l'abonnement se termine et la place est libérée. Fonds libérés à la fin de chaque mois payé.
- Annulation par le client : remboursée à 100 % jusqu'au début, refusée après l'encaissement direct (`CANCEL_AFTER_COLLECTION`). Annulation par l'établissement : l'espèce est rendue, la commission annulée ou créditée.
- Recherche publique `place-parking`, écran client « Mes places » (`mes-places`).
- Tests : `SpotBookingIT` (12), `my-spots.spec.ts`, `spot-search.spec.ts`.

## 5.11 QR code des places, entrées, sorties et dépassement (F-CLI-43, F-PRO-36, F-PRO-53)

- QR code de la place : jeton opaque de 192 bits préfixé `PKP-` (jamais l'identifiant), image privée `GET /me/spot-bookings/{id}/qr`. Un code inconnu ou d'un autre établissement donne 404.
- Le personnel scanne le code, ou saisit l'immatriculation, puis enregistre l'entrée (seulement dans la période réservée : 409 `OUTSIDE_PERIOD`) et la sortie (409 `NOT_INSIDE` si le véhicule n'est pas entré). L'écran « Scanner » reconnaît les codes `PKP-`.
- Dépassement : facturé à l'heure entamée au tarif horaire de la place, encaissé sur place (paiement `FRAIS` en espèces), commission due par l'établissement au taux « place » figé sur la réservation ; avis `spot.overstay` au client.
- Le plan d'occupation distingue RESERVEE et OCCUPEE (un véhicule resté après la fin reste OCCUPEE).
- Tests : `SpotAccessIT` (7), `SpotAccessServiceTest` (5), `owner-scan.spec.ts`, parcours `lot5.e2e.ts`.

## 5.12 Clôture : tableau de vérification (CLAUDE.md, règle 6)

« Fait » signifie : le code existe et le test cité le prouve. Les tests `*IT` sont dans `backend/src/test/java/sn/parkimarket/rental/api/` ; `SpotAccessServiceTest` est dans `spot/application/`.

### Ligne du lot 5 (cahier des charges 16.1)

| Fonctionnalité ou règle | État | Preuve |
| --- | --- | --- |
| F-PRO-32 État des lieux au départ (6 photos, km, carburant, remarques) et caution notée | Fait | `InspectionIT.fPro32_*`, `DepositIT.fPro32_*` |
| F-CLI-28 Signature de l'état des lieux par le client (non bloquante, avec désaccord) | Fait | `InspectionIT.fCli28_*` |
| 8.2 Caution reçue et rendue, jamais dans la commission | Fait | `DepositIT.s8_2_*` |
| F-PRO-33, RG-15 à RG-17 Retour avec état des lieux, frais, règlement par la caution, en espèces ou en ligne | Fait | `CheckOutIT` (`rg17_*`), `ReturnFeesTest` |
| F-CLI-54 Litige ouvert avec motif et photos, fonds bloqués, fenêtre en réglage | Fait | `DisputeIT.fCli54_*` |
| F-ADM-40, F-ADM-41 Décision de l'administrateur, dette au règlement suivant, lecture de la conversation journalisée | Fait | `DisputeIT.fAdm40_*`, `fAdm41_*` |
| RG-21 Commission recalculée sur ce que l'établissement garde, crédit si déjà réglée | Fait | `DisputeIT.rg21_*`, `CashCancellationIT.rg21_*`, `AdminAlertIT.rg21_*` |
| RG-22 Paiement direct annulé : rien à régler | Fait | `CancellationIT.rg22_*`, `CashCancellationIT.rg22_*` |
| F-PRO-35 Réservation au guichet, compte minimal, SMS avec la référence et le lien seulement | Fait | `CounterIT.fPro35_*` |
| F-CLI-43, F-PRO-36 QR code de location à jeton opaque, scan par le personnel de l'établissement seul | Fait | `CounterIT.fCli43_*`, `fPro36_*` |
| F-PRO-13 Alertes d'expiration des documents (J-30, J-7), annonce suspendue sans assurance | Fait | `DocumentExpiryIT.fPro13_*` |
| F-ADM-35 Blocage des espèces au-delà du plafond ou de l'ancienneté, une seule alerte | Fait | `CashBlockIT.fAdm35_*` |
| F-PRO-50, F-PRO-51 Zones, places, un tarif au moins | Fait | `SpotIT.fPro50_*`, `fPro51_*` |
| F-PRO-52 Plan d'occupation (libre, réservée, occupée, hors service) | Fait | `SpotIT.fPro52_*`, `SpotAccessIT.fPro52_*` |
| F-CLI-40 Recherche des places libres sur une période | Fait | `SpotBookingIT.fCli40_*` |
| F-CLI-41 Réservation et paiement d'une place (mêmes chemins qu'une location, double réservation refusée) | Fait | `SpotBookingIT.fCli41_*` |
| F-CLI-42 Abonnement mensuel, rappel 3 jours avant, renouvellement par un nouveau paiement, fin sans paiement | Fait | `SpotBookingIT.fCli42_*` |
| F-CLI-43 (places) QR code de la place à jeton opaque | Fait | `SpotAccessIT.fCli43_*` |
| F-PRO-53 Entrée et sortie par scan ou immatriculation, dépassement à l'heure entamée, commission due | Fait | `SpotAccessIT.fPro53_*`, `SpotAccessServiceTest` |
| Une location va de la réservation au check-out avec retenue sur caution ; un litige est tranché | Fait (au niveau de l'API) | `CheckOutIT.rg17_feesWithheldFromTheDeposit…`, `DisputeIT.fAdm40_*` ; aucun parcours Playwright de location (il n'en existait pas aux lots 3 et 4) |
| Parcours d'une place dans le navigateur (création, réservation payée, QR, entrée, dépassement, sortie) | Fait | `frontend/e2e/lot5.e2e.ts` |

### Lignes de 13.2 concernées

| Événement | État | Preuve |
| --- | --- | --- |
| Document de véhicule qui expire (J-30, J-7) : propriétaire, app et e-mail | Fait | `DocumentExpiryIT.fPro13_theOwnerIsWarned30DaysThen7DaysBefore…` |
| Blocage des espèces : propriétaire, une fois au blocage et une fois à la levée | Fait | `CashBlockIT.fAdm35_theOwnerIsNotifiedOnce…` |
| Litige ouvert, décision rendue : les deux parties | Fait | `DisputeIT.s13_2_bothPartiesAreToldWhenADisputeIsOpenedAndWhenItIsDecided` |
| Relance J+7 d'une commission espèces | Fait (lot 3) | `ReservationDeadlinesIT` |

### Ce qui reste hors du lot

- Aucune ligne du lot n'est reportée. Les choix par défaut à confirmer sont dans `docs/questions-ouvertes.md` (sections « Lot 5 »).
- Les étapes 5.6 à 5.11 ont été livrées dans un seul commit groupé : les fichiers partagés (`fr.json`, client généré, `SearchData`) rendaient des commits séparés impossibles à faire passer chacun au vert.

## 5.13 Ajoutée à la validation du 22/12/2026

- **Parcours Playwright de location** (`frontend/e2e/lot5-location.e2e.ts`) : réservation de 2 jours à 40 000 FCFA, paiement en ligne (80 000), identité validée, check-in avec 6 photos et caution de 100 000 notée reçue, check-out avec carburant (2 huitièmes à 5 000 = 10 000) et dégâts (20 000) retenus sur la caution (30 000), commission due de 1 000 sur le carburant seul (RG-17), fonds libérés (commission 8 000, reversement 72 000), litige ouvert par le client (reversement bloqué), puis remboursement partiel de 10 000 décidé par l'administrateur : commission recalculée à 7 000 et reversement de 63 000 (RG-21). Les montants sont vérifiés à l'écran (aperçu des frais, décision vue par le client et par l'établissement) puis en base. Raccourcis SQL pour la mise en place seulement : établissement, annonce, pièces d'identité validées (leur parcours existe aux lots 2 et 3). Il doit tourner après `lot1.e2e.ts` (il utilise le compte administrateur dont le mot de passe y est changé), comme `lot3.e2e.ts`.
- **Annulation d'une place par le client** (`SpotCancellationService`, `SpotCancellationTerms`, V63) :
  - à l'heure et au jour : 100 % jusqu'au début (inchangé) ;
  - au mois, renouvellements compris : barème SOUPLE lu dans `settings` (`cancellation.souple.*` : 100 % jusqu'à 24 h avant, puis 50 %), sans nouvelle clé, figé sur la réservation à sa création ; un mois commencé reste refusé (`CANCEL_TOO_LATE`) ;
  - pas encore payée (réservation ou renouvellement) : sans frais, le paiement commencé est annulé ;
  - commission : la part gardée est reversée à l'annulation, commission calculée sur elle seule au taux figé (RG-21) ; paiement direct non encaissé : rien n'est dû, aucune commission (RG-22) ; mode mixte : le barème s'applique à l'acompte payé en ligne.
- **Montant toujours recalculé côté serveur** : `GET /me/spot-bookings/{id}/cancel-quote` donne le montant remboursé ; `POST .../cancel` exige `expectedRefundAmount` ; un écart donne 409 `REFUND_CHANGED` sans annuler, et l'écran affiche le nouveau montant. Test avec une horloge pilotée (`MutableClock`).
- **Écrans** : « Mes places » montre le remboursement avant de confirmer ; la règle du mois (valeurs lues dans les réglages par `GET /public/spots/cancellation-terms`, texte dans `fr.json`) est affichée avant la réservation (recherche) et à côté du bouton « Payer » d'un mois en attente.
- **Constat sur la location, laissé à votre décision** : une annulation partielle d'une location par le client (50 %) ne libère jamais la part gardée par l'établissement (ni reversement ni commission retenue). Le correctif existe (libérer la part gardée à l'annulation, comme pour les places) mais il change l'attente d'un test existant (`CancellationIT.r9_3_inMixedModeTheScaleAppliesToTheDepositOnly` : « aucune commission »). Je ne l'ai pas appliqué ; voir `docs/questions-ouvertes.md`.
- Tests : `SpotCancellationIT` (14), `SpotCancellationTermsTest` (2), `my-spots.spec.ts` (+3), `spot-search.spec.ts` (+1), `lot5-location.e2e.ts`. `SpotBookingIT` : les trois annulations envoient maintenant le montant attendu (aucun montant attendu modifié).

### Tableau de clôture : lignes ajoutées ou modifiées par 5.13

| Fonctionnalité ou règle | État | Preuve |
| --- | --- | --- |
| F-CLI-41 Annulation à l'heure et au jour : 100 % jusqu'au début | Fait | `SpotCancellationIT.fCli41_anHourOrADayStaysRefundedInFull…`, `SpotBookingIT.fCli41_cancellingAPaidBooking…` |
| F-CLI-41, F-CLI-42 Annulation au mois (renouvellement compris) : barème SOUPLE des réglages, figé | Fait | `SpotCancellationIT.fCli41_aMonthCancelledMoreThan24Hours…`, `rg21_aMonthCancelledWithin24Hours…`, `fCli42_aSubscriptionMonthAndItsRenewal…`, `fCli41_theTermsAreFrozen…`, `SpotCancellationTermsTest` |
| RG-21 La commission suit le montant non remboursé (places) | Fait | `SpotCancellationIT.rg21_aMonthCancelledWithin24Hours…` (3 000 sur 30 000, reversement 27 000) |
| RG-22 Paiement direct non encaissé : rien n'est dû | Fait | `SpotCancellationIT.rg22_aDirectMonthNotCollected…` |
| Mode mixte : le barème s'applique à l'acompte en ligne | Fait | `SpotCancellationIT.rg21_inMixedModeTheScaleAppliesToTheDeposit…` |
| Pas encore payé : annulation sans frais | Fait | `SpotCancellationIT.fCli41_aMonthNotPaidYetIsCancelledWithoutFee…` |
| Montant recalculé côté serveur, 409 si le montant affiché a changé | Fait | `SpotCancellationIT.fCli41_ifTheRefundChangedSince…` (horloge pilotée), `…aClientCannotForceAnAmount…`, `…theExpectedAmountIsRequired`, `my-spots.spec.ts` |
| Règle d'annulation montrée avant le paiement, valeurs des réglages | Fait | `SpotCancellationIT.fCli41_theMonthlyRuleShownBeforePayment…`, `spot-search.spec.ts`, `my-spots.spec.ts` |
| Location de bout en bout dans le navigateur (réservation à litige tranché, montants à l'écran) | Fait | `frontend/e2e/lot5-location.e2e.ts` |
| Annulation partielle d'une location : part gardée libérée (RG-21) | Fait à l'étape 5.14 | `CancellationIT.rg21_…` |

## 5.14 Ajoutée à la validation du 23/12/2026

- **Annulation d'une location par le client (RG-21, RG-22)** : après le remboursement, si moins de 100 % est rendu, la part gardée est libérée tout de suite par `FundsReleaseService` : commission au taux figé sur ce qui est gardé, reversement du reste. Mode mixte : seul l'acompte gardé compte, rien n'est dû sur le solde non encaissé. La seule attente modifiée est celle de `CancellationIT.r9_3_inMixedModeTheScaleAppliesToTheDepositOnly` (autorisée) ; aucune autre attente de cette classe ne contredisait RG-21.
- **Client non présenté (8.4, option A, V64)** : barème « après le début » de la politique figée ; la part remboursable part tout de suite ; la part gardée reste bloquée `rental.no_show_contest_hours` (48 h, réglage) ; le client est prévenu par l'application et par SMS (remboursé, gardé, heure limite) ; sans contestation, `NoShowJob` libère la part gardée (commission au taux figé, RG-21) ; avec contestation (`POST /me/reservations/{id}/no-show-contest`), alerte « À traiter » `RENTAL_NO_SHOW_CONTESTED` et décision de l'administrateur avec motif : `ABSENCE_CONFIRMEE` (fonds libérés) ou `ABSENCE_ANNULEE` (client remboursé à 100 %, aucune commission, compteur d'absences corrigé). Paiement direct non encaissé : rien n'est dû, l'absence peut quand même être contestée.
- **Webhook (SEC-07)** : un événement signé dont le montant, la référence ou l'identifiant ne correspond pas, ou dont la référence est inconnue, crée une alerte `PAYMENT_WEBHOOK_MISMATCH`, une seule par événement, sans donnée personnelle. Une signature fausse n'en crée jamais.
- **Modules coupés (9.7)** : `payment.secure` coupé, le client lit encore ses paiements, son historique et ses reçus ; `payment.direct` coupé, il répond encore à « Avez-vous bien payé ? ». Deux attentes de tests contraires à la règle ont été remplacées (`PaymentIT.feature_onlinePayment…` : lecture 200 au lieu de 404 ; `DirectPaymentIT.feature_theChoiceOfMode…` : la réponse n'est plus refusée par le module, elle donne 409 tant que rien n'est encaissé).
- **Vérifié sans coder** : une location payée en ligne restée `CONFIRMEE` après sa fin, sans remise ni absence déclarée, n'est traitée par aucune tâche ; l'argent reste bloqué sans alerte (voir `questions-ouvertes.md`).
- Écrans : bouton « Contester mon absence » sur le détail de la réservation ; choix « Confirmer / Annuler l'absence » dans les alertes de l'administrateur.

### Tableau de clôture : lignes ajoutées ou modifiées par 5.14

| Fonctionnalité ou règle | État | Preuve |
| --- | --- | --- |
| RG-21 Annulation d'une location à 100 % : rien n'est libéré | Fait | `CancellationIT.rg21_cancellingAtOneHundredPercent…` |
| RG-21 Annulation à 50 % : part gardée libérée, commission 3 750, reversement 33 750 | Fait | `CancellationIT.rg21_cancellingAtFiftyPercent…` |
| RG-21 Annulation à 0 % (stricte) : tout est gardé, commission 7 500, reversement 67 500 | Fait | `CancellationIT.rg21_aStrictPolicyCancelled…` |
| RG-21, RG-22 Mode mixte : seul l'acompte gardé compte (750 et 6 750) | Fait | `CancellationIT.r9_3_inMixedMode…` |
| 8.4 Absence : barème des trois politiques, part remboursable rendue, part gardée bloquée 48 h | Fait | `NoShowIT.r8_4_aSoftPolicy…`, `…aModeratePolicy…`, `…aStrictPolicy…` |
| 8.4 Fin du délai avec l'horloge : libération, commission au taux figé, une seule fois | Fait | `NoShowIT.r8_4_withoutContestation…` |
| 8.4 Client prévenu (application, SMS) : remboursé, gardé, heure limite | Fait | `NoShowIT.r8_4_theClientIsTold…` |
| RG-22 Mode mixte et paiement direct non encaissé en cas d'absence | Fait | `NoShowIT.rg22_inMixedMode…`, `NoShowIT.rg22_aDirectPayment…` |
| 8.4 Contestation : fonds bloqués, une alerte ; décision confirmée ou annulée avec motif | Fait | `NoShowIT.r8_4_aContestedAbsence…`, `…theAdministratorConfirms…`, `…theAdministratorCancels…` |
| Accès à la contestation réservé au client de la réservation | Fait | `NoShowIT.sec_onlyTheClient…` |
| SEC-07 Webhook incohérent ou référence inconnue : une alerte par événement ; signature fausse : aucune | Fait | `PaymentIT.sec07_aSignedWebhook…`, `PaymentIT.sec07_aWrongSignature…` |
| 9.7 `payment.secure` coupé : paiements, historique et reçus lisibles | Fait | `PaymentIT.feature_onlinePayment…`, `MoneyDocumentsIT.s9_7_…SecurePayment…` |
| 9.7 `payment.direct` coupé : réponse « Avez-vous bien payé ? » possible | Fait | `DirectPaymentIT.feature_theClientCanStillAnswer…`, `MoneyDocumentsIT.s9_7_…DirectPayment…` |
| Écrans : contestation de l'absence et décisions de l'administrateur | Fait | `reservation-detail.spec.ts`, `alerts.spec.ts` |
| Location restée `CONFIRMEE` après sa fin : que devient l'argent | Constaté, non codé | `questions-ouvertes.md` (proposition à décider) |


## 5.15 Ajoutée à la validation du 23/12/2026

- **Alerte** : 24 h après la fin prévue (`rental.unfinished_alert_hours`, V65), une seule alerte « À traiter » `RENTAL_UNFINISHED` par réservation restée `CONFIRMEE`, pour les paiements en ligne, mixte et direct ; l'établissement est prévenu par l'application et par SMS. Rien n'est libéré automatiquement (`UnfinishedRentalJob`, toutes les 30 minutes).
- **Décision de l'administrateur, motif obligatoire (`AlertDecision`)** : `LOCATION_NON_TENUE` (client remboursé à 100 %, aucune commission, `ANNULEE_PARKING`, paiement direct en attente annulé, RG-22) ou `LOCATION_TENUE` (fonds libérés avec commission au taux figé, `TERMINEE` ; « Paiement reçu » reste possible pour le solde ou le paiement direct). Les deux parties sont prévenues.
- **Client** : après la fin prévue, annuler donne 409 `CANCEL_AFTER_END` et l'écran dit de contacter l'établissement.
- **Alerte fermée** quand l'établissement déclare l'absence, annule ou remet le véhicule entre-temps.
- **Écrans** : « Absence annulée » affiché sur le détail et la liste du client et sur la liste de l'établissement ; choix « a eu lieu / n'a pas eu lieu » dans les alertes.
- **Cahier des charges** : les transitions `CONFIRMEE` vers `TERMINEE` et `ANNULEE_PARKING` par l'administrateur sont ajoutées à 9.6.

### Tableau de clôture : lignes ajoutées ou modifiées par 5.15

| Fonctionnalité ou règle | État | Preuve |
| --- | --- | --- |
| Une alerte par réservation 24 h après la fin, tous modes de paiement, établissement prévenu (application, SMS), rien de libéré | Fait | `UnfinishedRentalIT.s9_6_oneAlertIsCreated24HoursAfterTheEnd…` |
| Location non tenue (en ligne) : 100 % remboursés, aucune commission, `ANNULEE_PARKING`, motif obligatoire | Fait | `UnfinishedRentalIT.s9_6_aRentalThatDidNotTakePlace…` |
| Location tenue (en ligne) : fonds libérés, commission 7 500, reversement 67 500, `TERMINEE` | Fait | `UnfinishedRentalIT.rg21_aRentalThatTookPlace…` |
| Paiement direct : « Paiement reçu » encore possible, commission créée ; non tenue : annulé, rien dû | Fait | `UnfinishedRentalIT.rg22_aDirectRentalThatTookPlace…` |
| Mode mixte : acompte remboursé ou gardé (commission sur l'acompte seul) | Fait | `UnfinishedRentalIT.rg22_inMixedMode…` |
| Après la fin prévue, le client ne peut plus annuler (409) | Fait | `UnfinishedRentalIT.s9_6_afterTheEndTheClientCanNoLongerCancel…`, `reservation-detail.spec.ts` |
| L'alerte se ferme si l'établissement déclare l'absence ou annule | Fait | `UnfinishedRentalIT.s9_6_theAlertClosesWhen…` |
| Seul un administrateur décide | Fait | `UnfinishedRentalIT.sec_onlyAnAdministrator…` |
| « Absence annulée » affiché | Fait | `reservation-detail.spec.ts` |
| Transition ajoutée à 9.6 et notée en questions ouvertes | Fait | `docs/cahier-des-charges.md`, `docs/questions-ouvertes.md` |

## Validation du lot 5 et report 6.0 (23/12/2026)

Le lot 5 (étapes 5.1 à 5.15) est validé le 23/12/2026, après les essais à la main. Les deux points à confirmer de la 5.15 sont validés.

| Fonctionnalité ou règle (report accepté) | État | Preuve |
| --- | --- | --- |
| 8.5 Place en paiement direct, véhicule entré puis sorti, sans encaissement : alerte après 24 h, une seule | Fait | `SpotUncollectedIT.s8_5_aDirectPlaceWhoseVehicleCameAndLeft…` |
| 8.5 Place en paiement direct, période finie sans entrée : alerte après 24 h | Fait | `SpotUncollectedIT.s8_5_aDirectPlaceWhosePeriodEnded…` |
| 8.5 Place en mode mixte, solde non encaissé : alerte ; solde encaissé : aucune | Fait | `SpotUncollectedIT.s8_5_aMixedPlace…` |
| 8.5 Place payée en ligne : aucune alerte | Fait | `SpotUncollectedIT.s8_5_anOnlinePlaceNeverRaisesTheAlert` |
| Location mixte jugée tenue puis solde de 60 000 : commission totale 7 500, dont 6 000 dus | Fait | `UnfinishedRentalIT.rg21_aMixedRentalJudgedHeld…` |
| Location directe jugée tenue, jamais encaissée : alerte `RENTAL_NOT_COLLECTED` | Fait | `UnfinishedRentalIT.s8_5_aDirectRentalJudgedHeld…` |

