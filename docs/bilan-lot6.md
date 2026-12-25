# Lot 6 – Monétisation et finitions : plan, décisions et état

Ligne du lot (16.1) : abonnements, mises en avant, tarifs saisonniers, import CSV, statistiques, rapports, alertes de
recherche, comparateur, prolongation, pages de contenu, bannières, SSR et SEO, suppression de compte.
**Terminé quand** : toutes les fonctionnalités marquées « 6 » sont couvertes et les parcours Playwright sont verts.
Puis tableau de clôture (CLAUDE.md, point 6).

## Plan validé le 23/12/2026 (corrigé)

Chaque étape : un commit, une CI verte, puis arrêt pour validation. L'utilisateur a demandé 6.1 à 6.4 d'affilée.

| Étape | Contenu | Règles et fonctionnalités |
| --- | --- | --- |
| **6.0** | Report du lot 5 : alerte « terminée sans encaissement » des places (faite, voir `bilan-lot5.md`) | 8.5 |
| **6.1** | Pages de contenu (CGU, CGV, confidentialité, FAQ, à propos, contact) et guides ; acceptation des CGU à l'inscription | F-ADM-51, SEO-21, SEC-09, F-CLI-01 |
| **6.2** | Suppression du compte et fermeture d'un établissement | F-CLI-06 |
| **6.3** | Polices hébergées par nous, plus d'appel à Google avant consentement, image de partage générée | UX-20, 15.6, SEO-04, MKT-13 |
| **6.4** | Pages ville × catégorie, texte construit sur les vraies données | SEO-20 |
| 6.5 | Tarifs saisonniers (plan court avant : argent) | F-PRO-23, RG-13 |
| 6.6 | Prolongation (plan court avant : argent) | F-CLI-27 |
| 6.7 | Import CSV de véhicules | F-PRO-16 |
| 6.8 | Statistiques de l'établissement | F-PRO-65 |
| 6.9 | Alertes de recherche (application et e-mail, 10 par client) | F-CLI-17, 13.2 |
| 6.10 | Comparateur et liens UTM | F-CLI-18, MKT-15 |
| 6.11 | Comptes administrateurs (code envoyé au titulaire, aucun mot de passe temporaire) | F-ADM-14 |
| 6.12 | Changement de numéro de téléphone (code sur le nouveau numéro, alerte sur l'ancien) | F-CLI-04 (profil) |
| 6.13 | Bannières, rapports mensuels PDF, conversions Google Ads | F-ADM-52, F-ADM-38, MKT-04 |
| 6.14 | Abonnements (plan court avant : argent) | F-ADM-37, F-PRO-64, RG-70 à RG-75 |
| 6.15 | Mises en avant, F-PRO-25 seulement (plan court avant : argent) | F-PRO-25 |
| 6.16 | Clôture : parcours Playwright, tableau de vérification de la ligne du lot | 16.1 |

Décisions de l'utilisateur (23/12/2026) : l'import CSV n'a aucun drapeau ; Excel est reporté (le CSV accepte « ; » et
« , », UTF-8 et Windows-1252) ; l'import crée des véhicules, pas des annonces (marque, modèle, plaque ou VIN si non
immatriculé obligatoires ; lignes valides importées, autres listées avec leur erreur) ; tarifs saisonniers sans
chevauchement, un jour en saison est facturé au prix saisonnier même pour une longue location ; prolongation : bloque
le calendrier seulement à l'acceptation (nouveau contrôle), en ligne elle ne vaut qu'une fois payée, supplément = prix
de la durée totale moins le prix déjà fixé (jamais négatif), 12 h de délai ou la fin de la location si elle arrive
avant ; alertes de recherche : 10 par client, application et e-mail seulement, pas de SMS ; F-PRO-26 n'existe pas.

## 6.1 Pages de contenu et guides (23/12/2026)

Migration V67 : `content_pages`, `content_page_revisions`, colonnes `terms_revision` / `terms_accepted_at`.

| Fonctionnalité ou règle | État | Preuve |
| --- | --- | --- |
| F-ADM-51 six pages existent en brouillon, invisibles du public | Fait | `ContentPageIT.fAdm51_theSixPagesExist…` |
| F-ADM-51 page publiée lue par tous, texte nettoyé (SEC-09) | Fait | `ContentPageIT.fAdm51_aPublishedPage…`, `ContentRendererTest` |
| F-ADM-51 chaque changement garde une révision et est journalisé | Fait | `ContentPageIT.fAdm51_everyChange…` |
| SEC-03 seul l'administrateur écrit (contrôle d'accès côté serveur) | Fait | `ContentPageIT.sec03_…` |
| SEO-21 guide : adresse tirée du titre, unicité, titre seul obligatoire | Fait | `ContentPageIT.seo21_…`, `fAdm51_titleIsTheOnlyRequiredField…`, `admin-page-edit.spec.ts` |
| SEO-05 pages et guides publiés dans le plan du site | Fait | `ContentPageIT.seo05_…` |
| SEO-03 modèle de titre « content » modifiable par l'administrateur | Fait | migration V67, `content-page.spec.ts` |
| F-CLI-01 inscription : acceptation sans case à cocher, révision enregistrée | Fait | `RegistrationIT.fCli01_signingUpRecords…`, `register.spec.ts` |
| Parcours : publication, lecture publique, pied de page, inscription | Fait | `e2e/lot6-contenu.e2e.ts` |

Champs obligatoires : le titre (identifie la page). Adresse, texte et « publiée » sont facultatifs.

## 6.2 Suppression du compte et fermeture d'un établissement (23/12/2026)

Migration V68 : la contrainte « numéro E.164 » ne s'applique plus aux comptes `SUPPRIME` (leur numéro devient un identifiant anonyme qui libère le vrai numéro).
Chaque module répond par son propre service (`AccountBlocker`, `ParkingBlocker`, `AccountEraser`) : aucun module n'appelle le dépôt d'un autre.

| Fonctionnalité ou règle | État | Preuve |
| --- | --- | --- |
| F-CLI-06 mot de passe exigé ; un faux mot de passe ne supprime rien | Fait | `AccountDeletionIT.fCli06_aWrongPasswordDeletesNothing`, `delete-account-section.spec.ts` |
| F-CLI-06 refus : location en cours (et vérification qui dit pourquoi) | Fait | `AccountDeletionIT.fCli06_aRentalInProgressBlocks…` |
| F-CLI-06 refus : achat, place, abonnement de place, remboursement dû | Fait | `PurchaseBlockersTest`, `SpotBlockersTest`, `RefundBlockerTest` |
| F-CLI-06 refus avec un litige ouvert, puis suppression acceptée une fois le litige tranché | Fait | `AccountDeletionIT.fCli06_anOpenDisputeBlocksTheDeletionOfTheAccount` |
| F-CLI-06 refus : argent dû à la personne ou par elle, établissement ouvert | Fait | `AccountDeletionIT.fCli06_anOwnerOwedMoney…` |
| F-CLI-06 le dernier super-administrateur ne se supprime pas | Fait | `AccountDeletionIT.fCli06_theLastSuperAdministrator…` |
| F-CLI-06 anonymisation : nom, numéro, e-mail, photo, adresse, ville, date de naissance, date du permis, langue, coordonnées de reversement, préférences et notifications, changement d'e-mail en attente, événements de mesure, sessions, pièces d'identité (fichiers et numéro), favoris, gestion ; historique financier conservé | Fait | `AccountDeletionIT.fCli06_everyPersonalFieldIsErasedAndEverySessionClosed`, `…anAccountWithoutOpenBusiness…` |
| F-CLI-06 les messages et avis écrits restent, sous « Utilisateur supprimé » (autre partie, litiges) ; le journal d'audit reste (traçabilité) avec l'identifiant anonyme, sans nom, numéro ni e-mail ; **les adresses IP du journal restent** | Fait, avec un choix à confirmer | `AccountDeletionIT` (aucun nom, numéro ni e-mail dans le journal) ; voir `questions-ouvertes.md` |
| F-CLI-06 « Fermer mon établissement » : mêmes refus, nom à recopier, propriétaire seulement, l'établissement disparaît | Fait | `AccountDeletionIT.fCli06_closing…`, `…aClosedEstablishmentDisappears…`, `…moneyOwedToTheEstablishmentBlocks…`, `close-establishment.spec.ts` |
| Parcours : suppression puis connexion refusée | Fait | `e2e/lot6-compte.e2e.ts` |

Champs obligatoires : le mot de passe (confirmation d'une action irréversible, SEC-01) et, pour fermer un établissement, son nom recopié (même raison).

## 6.3 Polices hébergées et image de partage (23/12/2026)

| Fonctionnalité ou règle | État | Preuve |
| --- | --- | --- |
| UX-20, 15.6 Syne et Figtree servies par le site (variables, latin et latin étendu, licences OFL jointes), plus aucun appel à Google | Fait | `e2e/lot6-polices.e2e.ts` (aucune requête vers Google ou Meta avant consentement, polices chargées depuis `/fonts`, fichiers présents) |
| SEO-04, MKT-13 image de partage 1 200 × 630 par annonce : photo, titre, prix, ville, nom du site, polices et couleurs de la charte | Fait | `ShareImageServiceTest` (3 + montants), `ShareImageIT` |
| Annonce cachée : pas d'image | Fait | `ShareImageIT.rg04_aHiddenListingGivesNoImage` |
| La fiche d'une annonce déclare cette image en `og:image` et `twitter:image` | Fait | `listing-page.ts` (adresse `/api/v1/public/listings/{id}/share-image`) |
| Image servie avec les polices dans l'image Docker | Fait | image construite avec `docker compose --profile app up --build` le 24/12/2026 : `docs/exemples/image-de-partage-titre-long.png` ; `Dockerfile` (`fontconfig`, `libfreetype6`) |
| `og:image` présent dans le HTML rendu par le serveur | Fait | `e2e/lot6-pages-ville.e2e.ts` |

Choix : l'image est dessinée par le serveur (Java 2D) avec des polices embarquées, mise en cache 6 h côté navigateur et CDN. Aucun montant ni texte de prix n'est dans le code : le prix vient de l'annonce, le nom du site de `seo.site_name`.

## 6.4 Pages ville × catégorie (24/12/2026)

Adresses (SEO-02, corrigées en 6.4 bis) : `/location-voiture/:ville`, `/location-:categorie/:ville` et `/voiture-a-vendre/:ville` ; les anciennes `/location/:categorie/:ville` et `/vente/:categorie/:ville` redirigent en 301. Migration V69 : seuil `seo.city_category.min_listings` (3 au départ), modèles `seo.city_category_rent|sale.title|description|intro`, tous modifiables par l'administrateur.

| Fonctionnalité ou règle | État | Preuve |
| --- | --- | --- |
| SEO-20 inventaire réel de la ville et de la catégorie (annonces visibles seulement) | Fait | `LandingIT.seo20_aSuspendedEstablishmentDoesNotCount`, `landing-page.spec.ts` |
| SEO-20 texte d'introduction construit sur les vraies données (nombre d'annonces, établissements, prix de départ) : deux pages n'ont jamais le même texte | Fait | `LandingIT.seo20_theIntroUsesTheRealCountAndStartingPriceSoPagesDiffer` |
| SEO-20 FAQ dont les réponses reprennent les vraies données, avec JSON-LD `FAQPage` | Fait | `landing-page.spec.ts` (3 questions, prix de départ dans la réponse) |
| SEO-20 indexée à partir du seuil réglable, sinon `noindex, follow` | Fait | `LandingIT.seo20_belowTheThreshold…`, `…fromTheThreshold…`, `…theThresholdComesFromTheSettings`, `landing-page.spec.ts` |
| SEO-05 la page entre dans le plan du site seulement au-dessus du seuil | Fait | `LandingIT` (plan du site avec et sans la page) |
| SEO-03 titre et description par modèles | Fait | V69, `SeoService.PAGES` ; `SeoIT` |
| Ville, catégorie ou type inconnus : 404 | Fait | `LandingIT.seo20_anUnknown…`, `e2e/lot6-pages-ville.e2e.ts` (rendu serveur, 200 et 404) |
| « Voitures importées de Belgique » (SEO-20) | Reporté | Demande une origine d'import sur les véhicules, absente du modèle : voir questions-ouvertes |

Aucun champ obligatoire nouveau.

## 6.4 bis Corrections (24/12/2026)

| Point | État | Preuve |
| --- | --- | --- |
| SEO-02 : une seule adresse par contenu, au format `/location-voiture/dakar`, `/location-{catégorie}/{ville}`, `/voiture-a-vendre/dakar` ; 301 depuis `/location/{catégorie}/{ville}` et `/vente/{catégorie}/{ville}` ; canonical, plan du site et liens internes sur cette adresse | Fait | `LandingIT.seo02_eachContentHasOneAddressInTheSeo02Format`, `e2e/lot6-pages-ville.e2e.ts` (200, 301, 404) |
| Pages ville : texte, FAQ et seuil d'indexation portés par la page de recherche, sans filtre | Fait | `LandingIT`, `e2e/lot6-pages-ville.e2e.ts` |
| Édition d'une page de contenu : après la création, un second « Enregistrer » modifie la page au lieu de créer un doublon (bug réel : le composant n'était pas recréé) | Fait | `admin-page-edit.spec.ts` |
| Suppression du compte : e-mail, photo, adresse, ville, date de naissance, date du permis, langue, coordonnées de reversement, préférences de notification, notifications, changement d'e-mail en attente, événements de mesure, sessions | Fait | `AccountDeletionIT.fCli06_everyPersonalFieldIsErasedAndEverySessionClosed` |
| Refus de suppression avec un litige ouvert (et acceptée une fois le litige tranché) | Fait | `AccountDeletionIT.fCli06_anOpenDisputeBlocksTheDeletionOfTheAccount` |
| og:image dans le HTML rendu par le serveur, et image servie | Fait | `e2e/lot6-pages-ville.e2e.ts` |
| Image de partage servie par le conteneur Docker (`docker compose --profile app up --build`) | Fait | exemple : `docs/exemples/image-de-partage-titre-long.png` |
| Contrôle d'accès administrateur des pages (SEC-03, et non SEC-02) | Fait | `ContentPageIT.sec03_onlyAnAdministratorReadsAndWritesPages` |


## 6.5 Tarifs saisonniers (F-PRO-23, RG-13)

| Point | État | Preuve |
| --- | --- | --- |
| Une tranche de 24 h prend le prix de saison de sa date de début, en heure de Dakar | Fait | `PricingServiceTest.fPro23_aSlotTakesThePriceOfItsStartDateInDakar` |
| 10 jours dont 3 à 35 000, jour 25 000, semaine 140 000 : **245 000 FCFA** | Fait | `PricingServiceTest.fPro23_tenDaysWithThreeAt35000AWeekAt140000Cost245000`, `SeasonalPricingIT.fPro23_tenDaysWithThreeInSeasonCost245000` |
| Les jours hors saison gardent RG-13 (forfait selon la durée totale, jamais plus cher que le jour) | Fait | `PricingServiceTest.fPro23_aSeasonDayInALongRental…`, `…aPackageDearerThanTheDailyPrice…`, `…withoutSeasonTheQuoteIsUnchanged` |
| Pas de chevauchement pour une annonce (contrainte `EXCLUDE` PostgreSQL, erreur `SEASON_OVERLAP` 409) | Fait | `SeasonalPricingIT.fPro23_twoOverlappingPeriods…`, `…theDatabaseAlsoRefusesAnOverlap` |
| Prix figé à la réservation : changer ou supprimer une saison ne touche pas l'existant (`reservations.tariff_snapshot`) | Fait | `SeasonalPricingIT.fPro23_theReservationKeepsItsPrice…` |
| Frais de retard (RG-15) au prix normal par jour | Fait | `PricingServiceTest.fPro23_lateFeesStayOnTheNormalDailyPrice` |
| Fiche : prix normal et périodes de saison affichées ; prix exact avec dates dans le devis | Fait | `SeasonalPricingIT.fPro23_publicListingShowsTheSeasons…`, `booking.spec.ts` |
| Éditeur d'annonce : ajouter, retirer des périodes (facultatif) | Fait | `listing-editor.spec.ts` |
| Accès : seul le propriétaire ou son équipe modifie les saisons | Fait | `SeasonalPricingIT.fPro23_aClientCannotChangeSeasons` |

Aucun champ obligatoire nouveau (une période n'existe qu'avec ses deux dates et son prix). Maximum de périodes : réglage `listings.max_seasons` (12).

## 6.6 Prolongation (F-CLI-27)

Jour 25 000, semaine 140 000, commission 10 % (taux figé sur la réservation).

| Point | État | Preuve |
| --- | --- | --- |
| 3 jours + 2 : supplément 50 000, commission 5 000 | Fait | `ReservationExtensionIT.fCli27_threeDaysPlusTwoCost50000WithACommissionOf5000` |
| 5 jours + 2 : supplément 15 000, commission 1 500 | Fait | `ReservationExtensionIT.fCli27_fiveDaysPlusTwoReachTheWeekAndCost15000WithACommissionOf1500` |
| 6 jours + 1 : supplément 0, valable dès l'acceptation, jamais négatif | Fait | `ReservationExtensionIT.fCli27_sixDaysPlusOneCostNothingBecauseTheWeekIsCheaper` |
| Tarif figé : un prix changé ensuite ne touche pas le supplément | Fait | `ReservationExtensionIT.fCli27_theSupplementUsesThePricesFrozenOnTheReservationNotTodaysPrices` |
| Demande seulement pendant la location (EN_COURS) et avant la fin prévue | Fait | `ReservationExtensionIT.fCli27_onlyDuringTheRentalAndBeforeThePlannedEnd` |
| Durée maximale de l'annonce respectée | Fait | `ReservationExtensionIT.fCli27_neverBeyondTheMaximumDurationOfTheListing` |
| Une demande à la fois (index unique en base) | Fait | `ReservationExtensionIT.fCli27_onlyOneRequestAtATime` |
| Rien n'est bloqué avant l'acceptation ; nouveau contrôle du calendrier, marge comprise, à l'acceptation | Fait | `ReservationExtensionIT.fCli27_aVehicleTakenMeanwhileMakesTheAcceptanceFail`, `…onlineTheExtensionOnlyCountsOncePaid` |
| Réponse sous 12 h (réglage `rental.extension_answer_hours`) ou avant la fin de la location si elle arrive avant, sinon expirée | Fait | `ReservationExtensionIT.fCli27_withoutAnAnswerTheRequestExpiresAfterTheDelay`, `…theAnswerIsDueBeforeTheEndOfTheRentalIfItComesFirst` |
| Refus : la réservation ne change pas | Fait | `ReservationExtensionIT.fCli27_aRefusalLeavesTheReservationUntouched` |
| En ligne : valable seulement une fois payée, dans `payment.expiry_minutes` ; sinon l'ancienne fin revient | Fait | `ReservationExtensionIT.fCli27_onlineTheExtensionOnlyCountsOncePaid`, `…withoutPaymentInTimeTheOldEndDateComesBack` |
| Direct ou mixte : supplément payé à l'établissement (encaissement attendu augmenté, ou nouvel encaissement si déjà encaissé) ; commission au taux figé | Fait | `ReservationExtensionIT.fCli27_directTheSupplement…`, `…directWithTheCashAlreadyCollected…` |
| Encaissement direct coupé : supplément payé en ligne | Fait | `ReservationExtensionIT.fCli27_directWithCashBlockedTheSupplementIsPaidOnline` |
| Libération automatique des fonds et rappels de fin suivent la nouvelle fin | Fait | `ReservationExtensionIT.fCli27_theAutomaticReleaseOfTheFundsFollowsTheNewEnd` |
| Retard (RG-15), km inclus et permis suivent la nouvelle fin | Fait | ces calculs lisent `endAt` et `days` de la réservation, mis à jour à l'application ; permis : contrôle à la demande dans `ReservationExtensionService.estimate` |
| Accès : le client de la réservation, le personnel de l'établissement seulement | Fait | `ReservationExtensionIT.sec03_onlyTheClientOfTheReservation…`, `OwnerRoutesAccessIT` |
| Transitions de la demande refusées hors du cycle | Fait | `ReservationExtensionTest` |
| Écrans : client (prix avant la demande, paiement), établissement (accepter, refuser) | Fait | `reservation-extension.spec.ts`, `owner-extension.spec.ts` |
| Parcours Playwright de la prolongation | Reporté | à la clôture du lot (6.16) |

Aucun champ obligatoire nouveau, hors la nouvelle date de fin elle-même.

## 6.7 Import de véhicules par fichier CSV (F-PRO-16)

| Point | État | Preuve |
| --- | --- | --- |
| Fichier modèle téléchargeable (CSV, séparateur « ; », UTF-8 avec BOM), qui s'importe tel quel | Fait | `VehicleImportIT.fPro16_theTemplateIsDownloadable` |
| Aperçu avant l'import : rien n'est créé, chaque ligne a son état | Fait | `VehicleImportIT.fPro16_thePreviewCreatesNothingAndListsEveryLine`, `vehicle-import.spec.ts` |
| Lignes valides importées, les autres listées avec leur erreur (jamais « tout ou rien ») | Fait | `VehicleImportIT.fPro16_validLinesAreImportedAndTheOthersListedWithTheirError` |
| Obligatoires : marque, modèle, immatriculation (ou châssis pour un non immatriculé) ; tout le reste facultatif | Fait | `VehicleImportIT.fPro16_anUnregisteredVehicleNeedsItsChassisNumberOnly` |
| Plaques en double signalées (dans le fichier et avec les véhicules existants), RG-03 | Fait | `VehicleImportIT.rg03_duplicatePlatesAreFlagged…` |
| Modèle inconnu : importé en saisie libre, listé chez l'administrateur (« à traiter », F-ADM-02) ; modèle connu : catégorie préremplie | Fait | `VehicleImportIT.fPro16_validLinesAreImported…` |
| Séparateurs « ; » et « , », UTF-8 et Windows-1252 | Fait | `VehicleImportIT.fPro16_acceptsCommasAndWindows1252FilesFromExcel` |
| 500 lignes au plus (réglage `vehicles.import_max_rows`) | Fait | `VehicleImportIT.fPro16_aFileOverTheLimitIsRefusedWhole` |
| Fichier des lignes refusées protégé contre les formules Excel (`=`, `+`, `-`, `@`) | Fait | `VehicleImportIT.sec06_theErrorFileCannotRunAFormulaInExcel`, `CsvTable.safe` |
| Accès : l'établissement du fichier seulement (propriétaire ou gestionnaire actif) | Fait | `VehicleImportIT.sec03_onlyTheEstablishmentOfTheFileCanImport`, `OwnerRoutesAccessIT` |
| Écran : modèle, choix du fichier, aperçu, import, lignes refusées | Fait | `vehicle-import.spec.ts` |
| Import Excel (.xlsx) | Reporté | décision du 23/12/2026 : le CSV suffit au lancement |

Correction après le premier CI de 6.7 : le téléchargement du fichier modèle ne contrôlait pas l'appartenance de l'établissement ; `OwnerRoutesAccessIT` l'a détecté (SEC-03), le contrôle est ajouté.

Correction de robustesse (F-ADM-51, 6.1) : le formulaire d'une page de contenu se remettait à zéro à chaque émission de l'adresse de route, même inchangée ; sous charge (CI), cela effaçait le titre en cours de saisie et faisait échouer par intermittence le parcours `lot6-contenu`. La remise à zéro n'a plus lieu que si l'identifiant change (`admin-page-edit.spec.ts`).

## 6.7 bis Vérifications (24/12/2026)

| Point | État | Preuve |
| --- | --- | --- |
| Supplément de prolongation payé après `payment.expiry_minutes` : prolongation rétablie si le véhicule est libre et la location en cours | Fait | `ReservationExtensionIT.fCli27_aSupplementPaidAfterTheDelayRestoresTheExtensionWhenTheVehicleIsStillFree` |
| Sinon (véhicule pris, ou location terminée) : supplément remboursé en entier (50 000) et client prévenu, comme en 3.5 | Fait | `…IsRefundedInFullWhenTheVehicleWasTakenMeanwhile`, `…IsRefundedWhenTheRentalIsOver` |
| Litige après prolongation en ligne (RG-21) : 3 jours + 2 = 125 000 payés, 10 000 remboursés, commission 11 500, reversement 103 500 | Fait | `ReservationExtensionIT.rg21_aDisputeAfterAnExtensionWorksOnTheWholeTotalSupplementIncluded` |
| Kilomètres inclus suivent le nouveau nombre de jours (5 × 200 km, 1 100 km roulés : 100 km en plus) | Fait | `ReservationExtensionIT.fCli27_theKilometresIncludedFollowTheNewNumberOfDays` |
| Retard compté depuis la nouvelle fin (0 avant, 125 min de retard : 9 375) | Fait | `ReservationExtensionIT.fCli27_theLateFeeCountsFromTheNewEndNotTheOldOne` |
| Permis valide jusqu'à la nouvelle fin | Fait | `ReservationExtensionIT.fCli27_theLicenceMustBeValidUntilTheNewEnd` |
| Recherche avec dates : prix tenant compte de la saison | **Non fait** | La recherche publique n'a aucun critère de dates (F-CLI-11, « dates ») : il n'y a donc pas de prix de recherche par période à vérifier. Le prix par dates existe sur la fiche et au devis (6.5, `SeasonalPricingIT`). Voir `questions-ouvertes.md` |
| « Mes places » à jour après un paiement confirmé tardivement | Fait | `my-spots.spec.ts` (relecture toutes les 5 s, une minute au plus, tant qu'un paiement en ligne est attendu) |
| `./mvnw verify` complet sur le code actuel | voir le compte rendu final | `/tmp/verify14.log` |

Un test de 6.7 bis a révélé un vrai défaut : un supplément confirmé après le délai était toujours remboursé, même quand le véhicule était libre ; il est maintenant rétabli (application corrigée, pas le test).

## 6.8 Statistiques de l'établissement (F-PRO-65)

Migration V73 : table `listing_view_days` (annonce, jour, compteur : rien d'autre), réglages `stats.bot_user_agents`, `stats.top_vehicles` (10), `stats.max_days` (366).
Écran : `espace/statistiques` (période par défaut : le mois en cours, comme le tableau de bord).

| Point | État | Preuve |
| --- | --- | --- |
| Revenus : même définition que le tableau de bord (une seule classe, `RentalRevenue`), par véhicule et au total | Fait | `OwnerStatsIT.fPro65_theRevenueIsTheDashboardRevenueSplitPerVehicle` (145 000 = 75 000 + 70 000, après commission égal à celui du tableau de bord) ; `OwnerOverviewIT` (inchangé, passe) |
| Revenus invisibles pour un gestionnaire (absents du JSON, côté serveur) | Fait | `OwnerStatsIT.fPro65_aManagerSeesTheStatisticsWithoutAnyRevenue`, `owner-stats.spec.ts` |
| Véhicules les plus loués (classement, plafonné par réglage) | Fait | `OwnerStatsIT.fPro65_theMostRentedVehicleComesFirst…` |
| Taux d'annulation : annulées sur (annulées + louées) | Fait | même test (1 sur 4 = 25 %) |
| Note moyenne de l'établissement | Fait | `OwnerStatsIT` (contrat), `owner-stats.spec.ts` ; calcul : `ReviewIT` |
| Période choisie, bornes contrôlées (fin avant début, plus de 366 jours : 400) | Fait | `OwnerStatsIT.fPro65_thePeriodLimitsWhatIsCounted`, `owner-stats.spec.ts` |
| Vues par annonce et par jour, sans donnée personnelle (ni IP, ni agent, ni personne conservés) | Fait | `OwnerStatsIT.fPro65_aViewIsCountedPerListingAndPerDayWithoutAnyPersonalData` (la table n'a que 3 colonnes) |
| Robots connus non comptés (liste dans les réglages), visite sans agent non comptée | Fait | `OwnerStatsIT.fPro65_knownBotsAndVisitsWithoutAnAgentAreNotCounted` |
| Équipe de l'établissement (propriétaire, gestionnaires) non comptée ; propriétaire d'un autre établissement compté | Fait | `OwnerStatsIT.fPro65_theEstablishmentTeamIsNotCounted` |
| Annonce cachée : aucune vue | Fait | `OwnerStatsIT.fPro65_aHiddenListingGetsNoViews` |
| Accès : autre établissement 404, sans connexion 401 ; route classée | Fait | `OwnerStatsIT.sec03_anotherEstablishmentCannotReadTheStatistics`, `OwnerRoutesAccessIT` |
| La vue est signalée par le navigateur, pas par le rendu serveur | Fait | `e2e/lot6-statistiques.e2e.ts` (CI) |

Aucun champ obligatoire.

## 6.9 Alertes de recherche (F-CLI-17)

Migration V74 : tables `search_alerts` (critères en JSON, jeton d'arrêt unique) et `search_alert_sends` (un jour d'envoi par client), réglages `alerts.max_per_client` (10), `alerts.send_hour` (8), `alerts.max_listed` (5).
Écrans : bouton « Me prévenir des nouvelles annonces » sur la recherche, `mes-alertes`, page `alertes/arreter/:token`.

| Point | État | Preuve |
| --- | --- | --- |
| Créer, lister, supprimer ses alertes ; nom facultatif | Fait | `SearchAlertIT.fCli17_aClientCreatesListsAndDeletesItsAlerts`, `alerts.spec.ts` |
| 10 alertes au plus par client, plafond lu dans les réglages (409 `ALERT_LIMIT`) | Fait | `SearchAlertIT.fCli17_aClientHasTenAlertsAtMostAndTheLimitIsASetting` |
| Une alerte n'est supprimable que par son propriétaire (404), connexion exigée (401) | Fait | `SearchAlertIT.fCli17_onlyTheOwnerOfAnAlertDeletesIt` |
| Une nouvelle annonce correspondante : un message dans l'application et par e-mail si l'adresse est prouvée | Fait | `SearchAlertIT.fCli17_aNewMatchingListingGivesOneMessage…` |
| E-mail non prouvé : application seulement | Fait | `SearchAlertIT.fCli17_withoutAProvenEmailTheMessageStaysInTheApp` |
| Jamais de SMS | Fait | `SearchAlertIT.fCli17_neverBySmsEvenWithAPhoneNumber…` |
| Un seul message groupé par jour, plusieurs alertes ; la même annonce n'est citée qu'une fois ; rien de plus le même jour | Fait | `SearchAlertIT.fCli17_severalAlertsGiveOneGroupedMessageAPerDay` |
| Sans nouvelle annonce : pas de message, la journée reste libre | Fait | `SearchAlertIT.fCli17_nothingNewMeansNoMessage…` |
| Seules les annonces correspondant aux critères, jamais une annonce cachée | Fait | `SearchAlertIT.fCli17_onlyListingsMatchingTheCriteriaAreSent`, `…aHiddenListingIsNeverSent` |
| Heure d'envoi lue dans les réglages | Fait | `SearchAlertIT.fCli17_theMessageDoesNotGoOutBeforeTheConfiguredHour` |
| Lien pour arrêter l'alerte : sans connexion, même réponse si le jeton est inconnu, jeton long et propre à chaque alerte, jamais renvoyé par la liste | Fait | `SearchAlertIT.fCli17_theStopLinkWorks…`, `…theTokenIsLongAndDifferent…` |
| La page d'arrêt n'agit qu'au clic (un aperçu de lien ne supprime rien) | Fait | `alerts.spec.ts` |
| Suppression du compte : alertes effacées | Fait | `SearchAlertIT.fCli06_theAlertsOfADeletedAccountAreErased` |
| Tâche planifiée toutes les heures (verrou ShedLock) | Fait (code) | `SearchAlertJob` ; désactivée en test, l'envoi est prouvé par `sendDue()` |

Aucun champ obligatoire.

## 6.10 Comparateur et liens UTM (F-CLI-18, MKT-15)

Migration V75 : réglages `compare.max_vehicles` (3), `marketing.utm_channels` (Facebook, Instagram, statut WhatsApp, au format `source|support|libellé`), `marketing.utm_campaign_prefix` (`annonce`).
Écrans : bouton « Comparer » sur chaque carte d'annonce, barre de sélection, page `comparateur`, page `espace/liens`.

| Point | État | Preuve |
| --- | --- | --- |
| Comparer côte à côte, dans l'ordre choisi | Fait | `CompareAndShareLinksIT.fCli18_twoRentalsAreComparedSideBySideInTheOrderAsked`, `compare-page.spec.ts` |
| 3 véhicules au plus ; le plafond est un réglage, publié pour l'écran | Fait | `CompareAndShareLinksIT.fCli18_threeVehiclesAtMostAndTheLimitIsASetting`, `…theLimitIsPublishedForTheScreen…`, `compare-selection.spec.ts` |
| Même offre : location avec location, vente avec vente (400 `COMPARE_TYPE`, aussi côté écran) | Fait | `CompareAndShareLinksIT.fCli18_aRentalAndASaleCannotBeComparedTogether`, `compare-selection.spec.ts` |
| Annonce plus en ligne : écartée sans bloquer la comparaison ; même identifiant compté une fois | Fait | `CompareAndShareLinksIT.fCli18_aListingNoLongerOnline…`, `compare-page.spec.ts` |
| Ni plaque ni châssis dans la comparaison | Fait | `CompareAndShareLinksIT.fCli18_theComparisonNeverShowsThePlate…` |
| Sélection gardée dans le navigateur (identifiant, offre, titre : rien de personnel) | Fait | `compare-selection.spec.ts` |
| Utilisable à 360 px : la page ne déborde pas, le tableau défile dans son cadre, libellés collés à gauche, boutons de 44 px | Fait (CI) | `e2e/lot6-comparateur.e2e.ts` (viewport 360 × 740) |
| Liens UTM : un par annonce en ligne et par réseau, avec source, support et campagne ; pas de lien pour un brouillon | Fait | `CompareAndShareLinksIT.mkt15_eachOnlineListingGetsOneCopyReadyLink…` |
| Réseaux et nom de campagne lus dans les réglages | Fait | `CompareAndShareLinksIT.mkt15_channelsAndCampaignNameComeFromTheSettings` |
| Source et campagne retrouvées sur la réservation | Fait | `TrackingIT` (capture à l'arrivée) et `CompareAndShareLinksIT.mkt15_theLinkCarriesTheSourceAndCampaign…` |
| Accès : autre établissement 404, client 403, sans connexion 401 ; route classée | Fait | `CompareAndShareLinksIT.mkt15_onlyTheTeamOfTheEstablishmentSeesTheLinks`, `OwnerRoutesAccessIT` |
| Copier le lien d'un geste | Fait | `owner-share-links.spec.ts` |

Aucun champ obligatoire.
