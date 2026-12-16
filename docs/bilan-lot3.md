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
