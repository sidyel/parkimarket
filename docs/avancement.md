# Avancement

Claude Code met ce fichier à jour à la fin de chaque fonctionnalité.

| Lot | Contenu | État |
| --- | --- | --- |
| 0 | Socle : projets, Docker, CI, erreurs, drapeaux de fonctionnalités | Terminé et validé (05/12/2026), CI verte |
| 1 | Comptes : inscription, OTP, connexion, profil, rôles, modules | Terminé et validé (14/12/2026) |
| 2 | Catalogue : établissements, véhicules, annonces, recherche, modération | Terminé et validé (16/12/2026) |
| 3 | Location et argent : réservations, paiements sécurisé et direct, commissions, règlements | Terminé et validé (17/12/2026). Reports validés : agrégateur de paiement réel (avant la mise en production), notification « Blocage des espèces » et RG-15 à 17 (lot 5), avis récents de F-PRO-60 (lot 4). Voir `docs/bilan-lot3.md` |
| 4 | Vente et social : essais, offres, achats, avis, messagerie, favoris, carte | Terminé et validé (18/12/2026), après vos tests à la main. Reports : test de la carte avec une vraie clé Geoapify (vous, avant la mise en production), lecture des conversations par l'admin F-ADM-41 et écran complet des litiges de location (lot 5). Voir `docs/bilan-lot4.md` |
| 5 | Opérations : états des lieux, caution, places, QR code, litiges, relances | Validé le 23/12/2026 : 5.1 à 5.15 faites ; report 6.0 fait (état des lieux, caution, retour et frais, litiges, guichet et QR code, reports du lot 3, alertes de documents, blocage des espèces, places, réservations et abonnements, QR code et dépassement), clôture avec tableau de vérification, détail dans `docs/bilan-lot5.md` |
| 6 | Monétisation et finitions : abonnements, mises en avant, statistiques, SEO | En cours (plan validé le 23/12/2026, voir `bilan-lot6.md`) : 6.0, 6.1 pages de contenu, 6.2 suppression du compte, 6.3 polices et image de partage, 6.4 pages ville × catégorie, 6.4 bis corrections, 6.5 tarifs saisonniers, 6.6 prolongation, 6.7 import CSV, 6.8 statistiques, 6.9 alertes de recherche, 6.10 comparateur et liens UTM faites |
| 7 | Appels d'offres | À faire |
| 8 | Vente internationale | À faire |

## Journal

<!-- Une ligne par fonctionnalité terminée : date · identifiants · commit -->

- 05/12/2026 · Projet Spring Boot 4.2, Spotless, JaCoCo · `46c6569`
- 05/12/2026 · Packages des modules (12.2, 10.7) · `9c567ba`
- 05/12/2026 · Erreurs RFC 7807, pagination, horloge, CORS, sécurité minimale (SEC-03, SEC-08, SEC-09) · `32365b9`
- 05/12/2026 · Migration V1 : extensions, `settings`, `audit_logs`, drapeaux (9.7, F-ADM-53) · `b1f2008`
- 05/12/2026 · `GET /api/v1/public/features` (9.7) · `6ba6cc9`
- 05/12/2026 · Profils `dev` et `test`, `/swagger-ui` · `7dde39c`
- 05/12/2026 · Application Angular 21 avec SSR (ENF-07, ENF-09) · `e4bae4c`
- 05/12/2026 · Charte, thème PrimeNG, Button, Badge, Field (UX-01, UX-03, UX-09, ENF-06) · `86408a4`
- 05/12/2026 · Client d'API généré (`npm run api:generate`) · `ef9e448`
- 05/12/2026 · En-tête, pied de page, accueil provisoire (9.7, UX-22) · `5147bc5`
- 05/12/2026 · Dockerfiles, profil Compose `app`, CI · `4e14dea`
- 05/12/2026 · Correctif du premier démarrage du serveur de développement · `61fab3b`
- 05/12/2026 · Documentation de l’API fermée hors profil `dev` (SEC-03) ; dépôt privé et première CI verte
- 05/12/2026 · 1.1 Inscription et validation par code (F-CLI-01, RG-03, SEC-01, SEC-04 envois, SEC-05) · `15a2d99`
- 05/12/2026 · Inscription sans révélation des comptes existants (F-CLI-01) · `e2e1090`
- 06/12/2026 · 1.2 Connexion, jetons, rôles, guards, premier administrateur (F-CLI-02, SEC-01 à 04) · `e9a24c5`
- 06/12/2026 · 1.3 Mot de passe oublié, limites de connexion par téléphone et adresse IP (F-CLI-03, SEC-04, SEC-05) · `daa716e`
- 06/12/2026 · Limites d’envoi de codes par destinataire et adresse IP (SEC-04, SEC-05) · `560615a`
- 06/12/2026 · 1.4 Profil, photo, changement d’adresse e-mail (F-CLI-04, SEC-06) · `921b2e8`
- 06/12/2026 · Alerte de sécurité à chaque changement d’e-mail ou de mot de passe (F-CLI-04, SEC-10) · `fd13217`
- 06/12/2026 · 1.5 Modules : `GET`/`PUT /admin/features`, un mode de paiement au moins actif, modules fermés côté API, journal d’audit, écran `/admin/modules` (9.7, F-ADM-53, SEC-10) · `2179331`
- 06/12/2026 · Modules sans code grisés et refusés à l’activation (`ImplementedFeatures`, 9.7) · `bd4fe1d`
- 06/12/2026 · 1.6 Clôture : 100 requêtes par minute et par IP, IP du visiteur transmise par le rendu serveur (SEC-04) ; parcours Playwright (inscription, connexion, mot de passe imposé, modules) et job CI `e2e` · `bd4fe1d`
- 14/12/2026 · 2.1 Référentiels : marques, modèles, catégories, villes, quartiers, équipements, données initiales, espace admin (F-ADM-23) · `55baebf`
- 14/12/2026 · 2.2 Utilisateurs : recherche, fiche et historique, suspension immédiate, réactivation, code de réinitialisation ; statut et rôles lus en base à chaque requête (F-ADM-10) · `44e1fbd`
- 14/12/2026 · 2.3 Demande d'établissement : formulaire, pièces privées, photos, stockage Cloudinary ou disque (F-PRO-01, F-PRO-03, SEC-06) · `6926f4b`
- 14/12/2026 · 2.4 Validation des établissements : « À traiter », validation, refus, correction, suspension, badge, rôle propriétaire, notifications (F-ADM-02, F-ADM-11, F-ADM-13) · `46aaf06`
- 14/12/2026 · 2.5 Profil de l'établissement : logo, bannière, horaires, services, paiement direct, espace propriétaire ; NINEA et RCCM facultatifs, badge recontrôlé à leur changement (F-PRO-02, F-PRO-03, F-ADM-11) · `afb02a3`
- 15/12/2026 · 2.6 Véhicules : saisie en trois étapes, photos, documents et badge « documents vérifiés », statuts manuels, modèles absents traités par l'administrateur, menu de l'espace propriétaire (F-PRO-10, F-PRO-11, F-PRO-12, F-PRO-14, F-ADM-02, RG-03)
- 15/12/2026 · 2.7 Annonces et modération : annonces de location et de vente, conditions de location, vue publique visible (RG-04) (F-PRO-20, F-PRO-21, F-PRO-24, F-ADM-20) · `257c172`
- 15/12/2026 · 2.8 Recherche publique : filtres, tris, pages lisibles, performance sur 10 000 annonces (F-CLI-11, F-CLI-12, ENF-01) · `3ea92f3`
- 15/12/2026 · 2.9 Fiche annonce et page établissement : redirections 301 et 404 (F-CLI-14, F-CLI-15, SEO-02) · `ac1dd0e`
- 15/12/2026 · 2.10 Accueil et liens réels de l'en-tête et du pied de page (F-CLI-10, SEO-22) · `f389fc6`
- 15/12/2026 · 2.11 Référencement technique : modèles réglables, canonique, noindex, JSON-LD, plan du site, robots (SEO-01 à 05, 07 à 09) · `2d8af6f`
- 15/12/2026 · 2.12 Clôture : mesure Lighthouse, parcours complet, bilan du lot · voir le commit suivant
- 15/12/2026 · 3.1 PricingService et CommissionCalculator purs, couverture de 100 % exigée par le build ; les 3 cas de 8.3 (RG-01, RG-12, RG-13, F-CLI-22)
- 15/12/2026 · 3.2 Taux de commission avec historique sans chevauchement et taux figés, paramètres généraux, journal d'audit consultable (F-ADM-31, F-ADM-50, F-ADM-53, section 8.2)
- 15/12/2026 · 3.3 Réservations, marge de préparation figée, maintenance, calendrier public, exclusion sans double réservation sous concurrence (RG-02, RG-10, RG-11, F-PRO-05, F-PRO-15, F-CLI-20)
- 15/12/2026 · 3.4 Identité du client : pièces, validation par l'admin ou au guichet, dates du conducteur, numéros masqués, photo visible selon la réservation (F-CLI-05, F-ADM-12, RG-14, SEC-10)
- 15/12/2026 · 3.5 Paiement en ligne : passerelle et faux service, webhook signé et idempotent, clé d'idempotence, expiration à 15 min (ShedLock), paiement tardif rétabli ou remboursé, plafond de 3 réservations en attente (8.6, SEC-07, F-CLI-26)
- 16/12/2026 · 3.7 Annulation et remboursements : barème 9.3 par politique (réglages), annulation par le client ou l'établissement, remboursement total ou partiel par l'administrateur, alerte au-delà de 3 annulations en 30 jours, remboursement refusé dans « À traiter » (RG-20, RG-21, RG-22, F-ADM-36)
- 16/12/2026 · 3.8 Libération des fonds et soldes : « Véhicule remis » (identité validée, RG-14) et « Véhicule rendu », libération au retour ou 48 h après la fin, 50 % après 24 h au-delà de 7 jours, reversements, soldes par propriétaire, coordonnées de reversement facultatives (8.3, 8.7, F-PRO-06, F-ADM-32)
- 16/12/2026 · 3.9 Règlements : un règlement solde tout ce qui est ouvert, sens et montant imposés par le solde net, règlement inverse pour corriger, jamais de modification (16.4, F-ADM-33, F-ADM-34, F-PRO-63)
- 16/12/2026 · 4.1 Gestionnaires : invitation par téléphone et SMS, rattachement automatique au numéro prouvé, retrait à effet immédiat, matrice de droits testée sur chaque route de l'espace (F-PRO-04, 2.1, SEC-03, SEC-04)
- 16/12/2026 · Alertes « À traiter » de l’administrateur : liste avec liens, traitement avec note et journal d’audit, décision sur la commission d’un paiement direct contesté, e-mail aux administrateurs (F-ADM-02, 8.4)
- 16/12/2026 · Retours avant validation du lot 3 : question « Avez-vous bien payé X FCFA ? » au client (8.4), calendrier des disponibilités à la réservation (F-CLI-20), correction de « Paiement reçu » côté établissement (F-PRO-34) et des liens directs vers les pages connectées du lot 3
- 16/12/2026 · 3.10 à 3.12 Écrans : réservation en trois écrans (prix exact, choix du paiement), suivi et annulation, réservations et finances de l'établissement, soldes, règlements et remboursements de l'administrateur, exports CSV (F-CLI-20 à F-CLI-27, F-PRO-30 à F-PRO-34, F-PRO-61 à F-PRO-63, F-ADM-30 à F-ADM-36)
- 16/12/2026 · 3.13 Notifications : centre dans l'application, préférences SMS et e-mail, rappels de début et de retour, relance d'une commission espèces à J+7 (13.2, F-CLI-55)
- 16/12/2026 · 3.14 Mesure : bandeau de consentement, GTM, GA4, Pixel Meta et API Conversions dédoublonnée, source de la visite conservée jusqu'à la réservation (MKT-01, MKT-02, MKT-05, MKT-10, MKT-11, 15.6)
- 15/12/2026 · 3.6 Paiement direct : choix du mode par module, mode mixte, accepter/refuser, espèces reçues et commission due, non présenté, confirmation du client (72 h), alertes « À traiter », démarrage refusé avec le faux agrégateur hors dev (8.4, RG-18, F-PRO-31, F-PRO-34, SEC-07)
- 17/12/2026 · Heures limites enregistrées sur la réservation, tâches planifiées lisant ces heures, affichage au client et à l'établissement (RG-18, 8.4, 8.5, 8.7) ; tableau de bord à deux chiffres (F-PRO-60)
- 17/12/2026 · 3.18 Argent : reçus PDF (OpenPDF), historique des paiements, date d'encaissement, relevé avec commission et net en CSV et PDF, fiche de règlement avec transactions soldées et justificatifs privés, alerte 8.5 (F-CLI-24, F-CLI-50, F-PRO-34, F-PRO-61, F-PRO-63, F-ADM-33)
- 17/12/2026 · 4.2 Messagerie : une conversation par client et établissement, contexte annonce ou réservation sur chaque message, pièces jointes privées, coordonnées masquées jusqu'à un engagement (option C), non-lus, SMS après 1 h une fois par série, écrans client et établissement (F-CLI-30, F-CLI-52, SEC-09, 13.2)
- 18/12/2026 · 4.3 à 4.6 Essais, offres, blocage d'achat, conclusion, fonds : essais et offres (F-CLI-31, F-CLI-32, F-PRO-40), blocage avec acompte en ligne et désistement (F-CLI-33, F-PRO-41, RG-30, RG-31), conclusion au prix final avec commission plafonnée et locations croisées (F-PRO-42, RG-32, RG-33, F-PRO-22), solde en ligne ou direct, remise, libération ou contestation des fonds (F-CLI-35, 8.7) ; écrans « Acheter », « Mes achats » et « Ventes » ; ventes de référence (a) et (b) en Playwright

## Reporté aux lots suivants

- Lot 6 : polices Syne et Figtree hébergées par nous (LCP de l'accueil à 2,8 s pour 2,5 s visés, UX-20) ; plus aucun appel à Google avant le consentement (section 15.6).
- Lots 3, 6, 7, 8 : retirer le module de `ImplementedFeatures` et poser `@RequiresFeature` sur chaque contrôleur de module (abonnements, mises en avant,
  appels d'offres, imports) ; consultation du journal d'audit par l'admin (F-ADM-53, lot 3).
- Services externes : existent déjà `SmsSender` (mock `MockSmsSender`), `FileStorage` (disque
  `LocalFileStorage`) et `EmailSender` (SMTP) ; reste l'interface `PaymentGateway` et son mock (lot 3).
  Les implémentations de production (SMS, Cloudinary) sont listées plus bas.
- Avec leurs lots : pipe des montants FCFA, adresses des liens de l'en-tête et du pied de page.
- Lot 2, avec les annonces (2.7, 2.8) : un compte suspendu (F-ADM-10) masque les annonces de tous ses
  établissements, comme RG-04.
- Mise en production : le numéro de pièce d'identité est stocké tel quel (3.4) ; le chiffrer, ou ne plus le demander (SEC-10).
- Lot 6 : image de partage générée (Syne et Figtree dans Docker), pages ville × catégorie (SEO-20), guides (SEO-21).
- Mise en production : stockage Cloudinary derrière `FileStorage` (construit à l'étape 2.3, `CLOUDINARY_URL` ;
  le stockage S3 n'est plus nécessaire) et fournisseur SMS (sans eux, l'API ne
  démarre pas hors `dev`).
- Lot 3 : ouvrir la photo de profil (privée, adresses signées) aux établissements où le client a une
  réservation, avec les pièces d'identité (F-CLI-05).
- Lot 2, étape 2.6 : réduire les photos à environ 2 000 px dans le navigateur avant l'envoi (ENF-03) ; le
  contrôle du serveur reste obligatoire.
- Mise en production : limites SEC-04 en mémoire (une seule instance de l'API) ; à déplacer vers Redis ou la base si l'API passe à plusieurs instances.
- Mise en production : relever le seuil de requêtes par IP (adresses partagées par les opérateurs mobiles
  et les campus) ; à terme, limite par utilisateur pour les requêtes connectées, par IP pour les visiteurs.
- Mise en production : ne pas publier le port du backend, l'API n'est joignable que par Nginx.
- Mise en production : ne faire confiance à `X-Forwarded-For` que depuis l'adresse de Nginx
  (`server.tomcat.remoteip.internal-proxies`, configurable par `.env`), et non depuis toute adresse privée.
- Mise en production : HTTPS, HSTS et CSP (SEC-08).
- Lot 2, étape 2.7 : publier une annonce exige année, carburant, boîte (F-CLI-11, SEO-03) et 3 photos ;
  une annonce de location exige une plaque.
- Lot 4 : le statut « vendu » ferme aussi les annonces du véhicule (RG-32, F-PRO-43).
- 18/12/2026 · 4.7 à 4.9 : cas croisés (partiel), avis, signalements, favoris, pastille de messages (F-CLI-51, F-CLI-53, F-CLI-16, F-PRO-60, F-ADM-21, F-ADM-22, RG-40, RG-41) · `7f7aed8`
- 18/12/2026 · 4.10 et 4.11 : carte Geoapify, annonce retirée 90 jours puis 410, flux Meta, WhatsApp option C, aide Google Business Profile (F-CLI-13, SEO-06, MKT-12, MKT-14, SEO-23) · voir le commit suivant
- 18/12/2026 · 4.12 : tableau de clôture du lot 4 dans `docs/bilan-lot4.md` ; lot non validé
- 18/12/2026 · 4.13 : décision admin sur achats contestés, bon de vente PDF, vente hors plateforme (F-PRO-43), signalements (avertir, suspendre), avis au tableau de bord, tri par distance, tests manquants ; tableau de clôture refait dans `docs/bilan-lot4.md` ; lot 4 non validé, en attente de votre accord

- 18/12/2026 · 4.14 : API Conversions pour AddToWishlist et Lead (MKT-10) ; lot 4 validé par l'utilisateur après ses tests
- 19/12/2026 · 5.1 : état des lieux au départ avec 6 photos privées, kilométrage, carburant, signature du client par SMS non bloquante (F-PRO-32, F-CLI-28) ; en attente de votre validation
- 19/12/2026 · 5.1 bis : remise fermée sans état des lieux (409), désaccord et photos du client à la signature
- 19/12/2026 · 5.2 : caution notée reçue et rendue, jamais dans la commission (8.2, F-PRO-32, F-PRO-33)
- 19/12/2026 · 5.3 : retour avec état des lieux, frais de retard, kilométrage, carburant et dégâts, règlement par la caution, en espèces ou en ligne (RG-15 à RG-17, F-PRO-33)
- 19/12/2026 · 5.4 : litiges de location, reversements bloqués, décision de l'administrateur, dette au règlement suivant, dossier et conversation (F-CLI-54, F-ADM-40, F-ADM-41)
- 19/12/2026 · 5.5 : réservation au guichet avec compte minimal et SMS d'activation, QR code à jeton opaque et scan par le personnel (F-PRO-35, F-CLI-43, F-PRO-36)
- 20/12/2026 · Corrections de 5.2 à 5.5 (RG-21 recalculée après litige, retour pendant un litige, `/return` fermé, lecture admin journalisée, favori stabilisé) et 5.6 annulation après encaissement direct, mode mixte recalculé (RG-21, RG-22)
- 20/12/2026 · 5.7 alertes d'expiration des documents et suspension de l'annonce sans assurance (F-PRO-13)
- 20/12/2026 · 5.8 blocage des espèces au-delà du plafond de dette ou d'ancienneté (F-ADM-35)
- 20/12/2026 · 5.9 places : zones, places, tarifs et plan d'occupation (F-PRO-50 à 52)
- 20/12/2026 · 5.10 réservation de place, paiement comme une location, abonnement mensuel avec rappel (F-CLI-40 à 42, 8.7)
- 20/12/2026 · 5.11 QR code des places, entrées et sorties, dépassement facturé à l'heure entamée (F-CLI-43, F-PRO-36, F-PRO-53)
- 20/12/2026 · 5.12 clôture du lot : parcours Playwright des places et tableau de vérification (`docs/bilan-lot5.md`)
- 22/12/2026 · 5.13 parcours Playwright de location, annulation d'une place au mois (barème SOUPLE, commission sur la part gardée, montant recalculé côté serveur) et règle montrée avant le paiement
- 23/12/2026 · 5.14 annulation d'une location (part gardée libérée, RG-21), absence du client avec contestation de 48 h, alerte du webhook, lecture des paiements et réponse du client quand un module est coupé
- 23/12/2026 · 5.15 locations restées confirmées après la fin prévue : alerte à traiter, décision de l'administrateur, annulation fermée au client
- 23/12/2026 · lot 5 validé par l'utilisateur ; 6.0 alerte « terminée sans encaissement » pour les places en paiement direct ou mixte (8.5)
- 23/12/2026 · 6.1 pages de contenu (CGU, CGV, confidentialité, FAQ, à propos, contact) et guides, acceptation des CGU à l'inscription sans case à cocher (F-ADM-51, SEO-21, SEC-09, F-CLI-01)
- 23/12/2026 · 6.2 suppression du compte avec refus (location, achat, place, abonnement de place, litige, argent dû, établissement ouvert, dernier super-administrateur) et « Fermer mon établissement » (F-CLI-06)
- 23/12/2026 · 6.3 polices Syne et Figtree hébergées (plus d'appel à Google), image de partage 1 200 × 630 générée par annonce (UX-20, 15.6, SEO-04, MKT-13)
- 24/12/2026 · 6.4 pages ville × catégorie (SEO-20) : seuil d'indexation réglable, texte et FAQ sur les vraies données, plan du site

- 24/12/2026 · 6.5 tarifs saisonniers (F-PRO-23, RG-13) : prix de saison par tranche de 24 h, sans chevauchement, tarif figé sur la réservation
- 24/12/2026 · 6.6 prolongation d'une location en cours (F-CLI-27) : demande, réponse sous 12 h, supplément au tarif et au taux figés, paiement en ligne dans le délai ou ancienne fin
- 24/12/2026 · 6.7 import de véhicules par fichier CSV (F-PRO-16) : fichier modèle, aperçu avant import, lignes valides importées, doublons signalés, fichier des lignes refusées protégé contre les formules Excel
- 24/12/2026 · 6.8 statistiques de l'établissement (F-PRO-65) : véhicules les plus loués, revenus par véhicule (même définition que le tableau de bord, invisibles d'un gestionnaire), taux d'annulation, note, vues par annonce et par jour sans donnée personnelle
- 24/12/2026 · 6.9 alertes de recherche (F-CLI-17) : 10 par client, un seul message groupé par jour (application et e-mail prouvé, jamais de SMS), lien pour arrêter chaque alerte sans connexion
- 24/12/2026 · 6.10 comparateur de 3 véhicules au plus de la même offre, utilisable dès 360 px (F-CLI-18), et liens UTM prêts à copier pour Facebook, Instagram et les statuts WhatsApp (MKT-15)
