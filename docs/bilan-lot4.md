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

### Étapes 4.3 à 4.12 : à faire

Reprise à la 4.3 (essais et offres), dans l'ordre du tableau. La 4.3 et la 4.4 ajoutent chacune leur
`ContactUnlockSource` (essai confirmé, achat bloqué) : sans cela, l'option C ne s'ouvre que par la location.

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
