# Cahier des charges – Plateforme de gestion de parkings (location, vente, réservation)

Nov 29, 2026 · @sidy

## 1. Présentation du projet

La plateforme est une marketplace web où tout propriétaire de parking ouvre sa vitrine en ligne pour louer, vendre et faire réserver ses véhicules. Les clients paient en ligne ou en espèces au parking, et la plateforme prélève une commission sur chaque transaction. Le frontend est en Angular, le backend en Spring Boot, et l'implémentation est confiée à Claude Code, lot par lot.

**Deux modules complètent l'offre :** la vente par des vendeurs établis à l'étranger, avec expédition au Sénégal (section 6), et les appels d'offres, où un client publie son besoin et reçoit les offres des établissements (section 7). Dans ce document, « parking » désigne tout établissement vendeur : parking, concession, agence de location ou vendeur international.

**Nom provisoire :** ParkiMarket (à remplacer). **Pays cible :** Sénégal. **Devise :** franc CFA (XOF). **Langue :** français (architecture prête pour l'anglais).

### 1.1 Objectifs

1. Permettre à un propriétaire de parking de publier son parc de véhicules en moins de 15 minutes.
2. Permettre à un client de trouver, réserver et payer un véhicule en moins de 5 minutes.
3. Gérer sans double réservation les calendriers de location de tous les parkings.
4. Suivre chaque transaction, payée en ligne ou en espèces, et la commission due à la plateforme.
5. Donner à l'administrateur une vue complète : parkings, annonces, transactions, litiges, revenus.

### 1.2 Périmètre

| Dans le périmètre | Hors périmètre (version 1) |
| --- | --- |
| Location de véhicules avec ou sans chauffeur | Assurance intégrée à la location |
| Vente de véhicules (neufs et d'occasion) | Financement ou crédit auto |
| Réservation de véhicules (location) et réservation d'achat avec acompte | Suivi GPS des véhicules en temps réel |
| Location de places de parking (heure, jour, mois) | Application mobile native (prévue en phase 2) |
| Paiement en ligne (Wave, Orange Money, Free Money, carte) et paiement en espèces | Comptabilité complète des parkings |
| Commissions, abonnements et mise en avant d'annonces | Plusieurs pays et plusieurs devises |
| Espaces client, propriétaire et administrateur |  |
| Vente par des vendeurs établis à l'étranger, avec expédition au Sénégal et suivi | Dédouanement fait par la plateforme (il reste fait par le client ou un transitaire) |
| Appels d'offres : demandes de location en volume et demandes d'achat | Contrôle du respect du Code électoral par les demandeurs |

### 1.3 Glossaire

| Terme | Définition |
| --- | --- |
| Parking | Établissement d'un propriétaire, avec une adresse, des horaires et des véhicules ou places. C'est la « boutique » du vendeur. |
| Propriétaire | Utilisateur qui possède un ou plusieurs parkings et publie des annonces. |
| Gestionnaire | Employé d'un parking, créé par le propriétaire, avec des droits limités. |
| Véhicule | Bien physique enregistré dans un parking (marque, modèle, immatriculation, documents). |
| Annonce | Offre publiée sur un véhicule : location, vente, ou les deux. |
| Place | Emplacement de stationnement loué à l'heure, au jour ou au mois. |
| Réservation | Demande de location d'un véhicule ou d'une place pour une période donnée. |
| Réservation d'achat | Blocage d'un véhicule en vente pour un client, avec ou sans acompte. |
| Caution | Somme bloquée ou déposée pendant la location, rendue au retour si le véhicule est intact. |
| Commission | Part revenant à la plateforme sur chaque transaction. |
| Règlement | Opération par laquelle l'admin et le propriétaire soldent les commissions dues sur les paiements en espèces, ou les reversements dus sur les paiements en ligne. |
| État des lieux | Constat avec photos fait à la remise (check-in) et au retour (check-out) d'un véhicule. |
| Établissement | Tout vendeur de la plateforme : parking, concession, agence de location ou vendeur international. Dans ce document, « parking » désigne tout établissement. |
| Concessionnaire | Établissement qui vend des véhicules neufs ou d'occasion, avec ou sans location. |
| Vendeur international | Établissement situé hors du Sénégal qui vend des véhicules à expédier au Sénégal. |
| Appel d'offres (demande) | Besoin publié par un client (location en volume ou achat), auquel les établissements répondent par des offres. |
| Offre | Réponse d'un établissement à une demande : véhicules, prix, conditions, validité. |
| Réservation groupée | Ensemble des réservations de location créées par une même offre acceptée. |
| Séquestre | Argent payé en ligne, gardé par la plateforme et reversé au vendeur par étapes. |
| Incoterm | Règle qui fixe jusqu'où le vendeur paie le transport (FOB : jusqu'au port de départ ; CIF : jusqu'au port d'arrivée, assurance comprise). |
| Transitaire | Professionnel qui s'occupe du dédouanement et de la sortie du véhicule du port. |

## 2. Acteurs et rôles

Cinq rôles existent. Un même compte peut être client et propriétaire : le rôle propriétaire s'ajoute après validation du parking par l'admin.

| Rôle (code) | Qui | Accès |
| --- | --- | --- |
| Visiteur (non connecté) | Toute personne sur le site | Recherche, consultation des annonces et des parkings, inscription |
| Client (`ROLE_CLIENT`) | Personne inscrite | Réserver, louer, acheter, payer, noter, signaler |
| Propriétaire (`ROLE_OWNER`) | Propriétaire d'un ou plusieurs parkings validés | Espace propriétaire complet pour ses parkings |
| Gestionnaire (`ROLE_MANAGER`) | Employé rattaché à un parking | Opérations quotidiennes du parking, sans finances ni paramètres |
| Administrateur (`ROLE_ADMIN`) | Équipe de la plateforme | Tout, plus validation, modération, finances et paramètres |
| Vendeur international (ROLE\_OWNER, établissement de type VENDEUR\_INTERNATIONAL) | Entreprise établie hors du Sénégal | Espace propriétaire adapté : annonces à importer, commandes, suivi d'expédition, réponses aux appels d'offres |

### 2.1 Matrice des permissions

O = autorisé ; P = seulement sur ses propres données ; — = interdit.

| Action | Visiteur | Client | Gestionnaire | Propriétaire | Admin |
| --- | --- | --- | --- | --- | --- |
| Rechercher et voir les annonces | O | O | O | O | O |
| Réserver, louer, acheter | — | O | — | O | — |
| Payer en ligne ou choisir les espèces | — | P | — | P | — |
| Laisser un avis | — | P (après transaction terminée) | — | P | — |
| Créer un parking | — | O (demande) | — | O | O |
| Ajouter ou modifier un véhicule et une annonce | — | — | P | P | O |
| Accepter ou refuser une réservation | — | — | P | P | O |
| Faire le check-in et le check-out | — | — | P | P | O |
| Encaisser et confirmer un paiement en espèces | — | — | P | P | O |
| Voir les revenus et les commissions | — | — | — | P | O |
| Gérer les gestionnaires du parking | — | — | — | P | O |
| Valider un parking ou une annonce | — | — | — | — | O |
| Enregistrer un règlement de commission | — | — | — | — | O |
| Trancher un litige | — | — | — | — | O |
| Suspendre un compte | — | — | — | — | O |
| Modifier les paramètres (taux, plans, catégories) | — | — | — | — | O |
| Publier un appel d'offres | — | O (identité vérifiée) | — | O | — |
| Répondre à un appel d'offres | — | — | P | P | — |
| Mettre à jour une expédition (import) | — | — | P | P | O |
| Valider une organisation, une demande ou un vendeur international | — | — | — | — | O |

## 3. Fonctionnalités Client

Chaque fonctionnalité porte un identifiant à citer dans les commits et les tests. La colonne Lot renvoie au plan de réalisation (section 16).

### 3.1 Compte et profil

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-CLI-01 | Inscription | Nom, prénom, téléphone (obligatoire, numéro international au format E.164, +221 proposé par défaut), e-mail, mot de passe. Validation par code OTP envoyé par SMS si le pays du numéro figure dans le paramètre `sms.allowed_countries`, sinon par e-mail, alors obligatoire. L'inscription ne révèle pas si un compte existe : la réponse est la même, et le titulaire d'un compte existant reçoit à la place du code un message l'invitant à se connecter ou à réinitialiser son mot de passe. | 1 |
| F-CLI-02 | Connexion | Par téléphone ou e-mail + mot de passe. Jeton JWT d'accès (15 min) et jeton de rafraîchissement (7 jours). | 1 |
| F-CLI-03 | Mot de passe oublié | Réinitialisation par code OTP, valable 10 minutes. SMS vers un numéro d’un pays couvert, copie à l’adresse e-mail prouvée. Même réponse que le compte existe ou non. Ferme les connexions ouvertes. | 1 |
| F-CLI-04 | Profil | Prénom, nom, photo, adresse, ville, date de naissance, langue préférée. Changement d’e-mail confirmé par un code envoyé à la nouvelle adresse ; téléphone non modifiable au lot 1. Alerte envoyée à l’ancienne adresse prouvée (sinon par SMS) lors d’un changement d’e-mail ou de mot de passe. | 1 |
| F-CLI-05 | Vérification d'identité | Téléversement CNI ou passeport et permis de conduire. Obligatoire avant la première location sans chauffeur. Validation par l'admin ou le propriétaire. | 3 |
| F-CLI-06 | Suppression du compte | Possible seulement sans réservation en cours ni solde dû. Données anonymisées, historique financier conservé. | 6 |

### 3.2 Recherche et consultation

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-CLI-10 | Page d'accueil | Barre de recherche, annonces à la une, parkings populaires, catégories (citadine, SUV, 4x4, utilitaire, minibus, luxe). | 2 |
| F-CLI-11 | Recherche multicritère | Type d'offre (location, vente, place), ville, quartier, dates, marque, modèle, année, prix min et max, carburant, boîte, nombre de places, avec ou sans chauffeur, climatisation. | 2 |
| F-CLI-12 | Tri et pagination | Tri par prix, date de publication, note, distance. 20 résultats par page. | 2 |
| F-CLI-13 | Carte | Affichage des parkings sur une carte (OpenStreetMap / Leaflet), recherche autour de moi. | 4 |
| F-CLI-14 | Fiche annonce | Galerie photos (jusqu'à 15), caractéristiques, prix, conditions (caution, kilométrage inclus, âge minimum), calendrier de disponibilité, parking et note, avis. | 2 |
| F-CLI-15 | Page parking | Présentation, adresse, horaires, carte, toutes ses annonces, note moyenne, badge « vérifié ». | 2 |
| F-CLI-16 | Favoris | Ajouter et retirer une annonce des favoris. | 4 |
| F-CLI-17 | Alertes de recherche | Enregistrer une recherche et être notifié des nouvelles annonces correspondantes. | 6 |
| F-CLI-18 | Comparateur | Comparer jusqu'à 3 véhicules côte à côte. | 6 |

### 3.3 Location et réservation de véhicule

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-CLI-20 | Choix des dates | Sélection début et fin (date + heure) sur le calendrier. Les périodes indisponibles sont grisées. | 3 |
| F-CLI-21 | Options | Chauffeur, siège enfant, GPS, livraison à une adresse, kilométrage supplémentaire. Prix ajouté au total. | 3 |
| F-CLI-22 | Récapitulatif | Détail du prix : jours × tarif, options, remise de durée, frais de service, caution, total. | 3 |
| F-CLI-23 | Choix du mode de paiement | Paiement sécurisé : le client paie en ligne (Wave, Orange Money, Free Money, carte) et l'argent reste bloqué sur la plateforme jusqu'à la remise. Ou paiement direct : le client négocie et paie l'établissement lui-même (espèces, mobile money, virement). Voir section 8. | 3 |
| F-CLI-24 | Confirmation | Réservation créée avec un numéro unique (ex. RES-2026-000123). Reçu PDF et notification. | 3 |
| F-CLI-25 | Mes réservations | Liste par statut (à venir, en cours, terminées, annulées) et détail. | 3 |
| F-CLI-26 | Annulation | Selon la politique d'annulation du parking (section 9). Remboursement calculé automatiquement. | 3 |
| F-CLI-27 | Prolongation | Demande de prolongation pendant la location, si le véhicule est libre. Le propriétaire accepte ou refuse. | 6 |
| F-CLI-28 | État des lieux | Consultation des photos et du constat de départ et de retour. Signature électronique simple (case à cocher + code OTP). | 5 |

### 3.4 Achat de véhicule

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-CLI-30 | Demande d'information | Message au parking depuis l'annonce de vente. | 4 |
| F-CLI-31 | Demande d'essai | Proposition de date et d'heure d'essai. Le parking confirme ou propose une autre date. | 4 |
| F-CLI-32 | Offre de prix | Proposition d'un prix inférieur, si l'annonce accepte la négociation. Le parking accepte, refuse ou fait une contre-offre. | 4 |
| F-CLI-33 | Réservation d'achat | Blocage du véhicule pendant 72 h (réglable). Avec acompte en ligne, ou sans acompte avec paiement en espèces au parking. | 4 |
| F-CLI-34 | Finalisation | Paiement du solde (en ligne ou en espèces). Le parking confirme la remise du véhicule et des documents. Bon de vente PDF. | 4 |
| F-CLI-35 | Mes achats | Historique des achats, documents et bons de vente. | 4 |

### 3.5 Location de places de parking

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-CLI-40 | Recherche de place | Par ville, quartier, dates et type (couverte, extérieure, gardiennée). | 5 |
| F-CLI-41 | Réservation de place | À l'heure, au jour ou au mois. Saisie de l'immatriculation du véhicule stationné. | 5 |
| F-CLI-42 | Abonnement mensuel | Renouvellement mensuel avec rappel 3 jours avant l'échéance. | 5 |
| F-CLI-43 | QR code d'accès | QR code de réservation à présenter à l'entrée, scanné par le gestionnaire. | 5 |

### 3.6 Paiements, avis et assistance

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-CLI-50 | Historique des paiements | Liste des paiements, remboursements et cautions, avec reçus PDF. | 3 |
| F-CLI-51 | Avis | Note de 1 à 5 et commentaire sur l'annonce et le parking, seulement après une transaction terminée. Un avis par transaction. | 4 |
| F-CLI-52 | Messagerie | Conversation avec le parking, liée à une annonce ou une réservation. | 4 |
| F-CLI-53 | Signalement | Signaler une annonce ou un parking (fraude, contenu inexact). | 4 |
| F-CLI-54 | Ouverture de litige | Sur une réservation ou un achat : motif, description, pièces jointes. Suivi du statut. | 5 |
| F-CLI-55 | Notifications | Centre de notifications dans l'application + SMS et e-mail selon les préférences. | 3 |

## 4. Fonctionnalités Propriétaire de parking

Le propriétaire gère sa vitrine, son parc, ses réservations, ses ventes et ses encaissements en espèces depuis un espace dédié. Le gestionnaire a accès aux mêmes écrans, sauf finances, abonnement et paramètres.

### 4.1 Inscription et parking

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-PRO-01 | Demande d'ouverture de parking | Nom commercial, NINEA, registre de commerce (RCCM), pièce d'identité du gérant, adresse, ville, coordonnées GPS, téléphone, photos. Statut « en attente de validation ». | 2 |
| F-PRO-02 | Profil du parking | Logo, bannière, description, horaires par jour, services (lavage, gardiennage, livraison), moyens de paiement acceptés (dont espèces oui ou non). | 2 |
| F-PRO-03 | Plusieurs parkings | Un propriétaire peut avoir plusieurs parkings, chacun validé séparément. Sélecteur de parking dans l'espace. | 2 |
| F-PRO-04 | Gestionnaires | Inviter un gestionnaire par téléphone, le rattacher à un ou plusieurs parkings, le désactiver. | 4 |
| F-PRO-05 | Politique de location | Caution par défaut, âge minimum, ancienneté du permis, kilométrage inclus par jour, prix du km supplémentaire, politique d'annulation (souple, modérée, stricte), confirmation automatique ou manuelle. | 3 |
| F-PRO-06 | Coordonnées de reversement | Numéro Wave ou Orange Money, ou RIB, pour recevoir les reversements des paiements en ligne. | 3 |

### 4.2 Parc de véhicules

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-PRO-10 | Ajout d'un véhicule | Marque, modèle, version, année, immatriculation (unique), numéro de châssis (VIN), couleur, carburant, boîte, places, portes, kilométrage, climatisation, équipements. | 2 |
| F-PRO-11 | Photos | 3 à 15 photos, 5 Mo maximum chacune, JPEG ou PNG ou WebP. Ordre réglable, photo principale. | 2 |
| F-PRO-12 | Documents | Carte grise, assurance (avec date d'expiration), visite technique (avec date d'expiration). Documents privés, visibles par l'admin seulement. | 2 |
| F-PRO-13 | Alerte d'expiration | Alerte 30 jours et 7 jours avant l'expiration de l'assurance ou de la visite technique. Une annonce de location est suspendue si l'assurance est expirée. | 5 |
| F-PRO-14 | Statut du véhicule | Disponible, loué, réservé à l'achat, vendu, en maintenance, inactif. | 2 |
| F-PRO-15 | Maintenance | Périodes d'indisponibilité (entretien, réparation) qui bloquent le calendrier. | 3 |
| F-PRO-16 | Import en masse | Import de véhicules par fichier CSV ou Excel, avec un modèle téléchargeable. | 6 |

### 4.3 Annonces

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-PRO-20 | Annonce de location | Prix par jour, prix par semaine et par mois (facultatifs), prix avec chauffeur, caution, options payantes, durée minimum et maximum. | 2 |
| F-PRO-21 | Annonce de vente | Prix, négociable oui ou non, état (neuf, occasion), garantie, historique d'entretien, montant d'acompte demandé. | 2 |
| F-PRO-22 | Location et vente à la fois | Un véhicule peut avoir les deux annonces. Une réservation d'achat suspend l'annonce de location, et une location en cours empêche la remise de la vente. | 4 |
| F-PRO-23 | Tarifs saisonniers | Prix différents sur une période (fêtes, Magal, Tabaski, vacances). | 6 |
| F-PRO-24 | Publication | Brouillon, puis soumission. Publication immédiate pour les parkings vérifiés, sinon modération par l'admin. | 2 |
| F-PRO-25 | Mise en avant | Achat d'une mise en avant (à la une, en tête de recherche, badge urgent) pour 7, 15 ou 30 jours. | 6 |

### 4.4 Réservations et opérations

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-PRO-30 | Liste des réservations | Filtres par statut, véhicule, dates, mode de paiement. Vue liste et vue calendrier (planning de tout le parc). | 3 |
| F-PRO-31 | Accepter ou refuser | En confirmation manuelle, réponse sous 24 h, sinon annulation automatique et remboursement. | 3 |
| F-PRO-32 | Check-in | Remise du véhicule : contrôle de la pièce d'identité et du permis, kilométrage, niveau de carburant, photos (au moins 6), remarques, encaissement de la caution si espèces. | 5 |
| F-PRO-33 | Check-out | Retour : kilométrage, carburant, photos, dommages constatés, frais supplémentaires (km, carburant, retard, dégâts), restitution de la caution totale ou partielle. | 5 |
| F-PRO-34 | Encaissement en espèces | Confirmation de la réception du montant en espèces, avec le montant reçu et la date. Génère le reçu et la commission due (section 8). | 3 |
| F-PRO-35 | Réservation au guichet | Créer une réservation pour un client venu sur place (avec son téléphone), pour bloquer le calendrier. La commission s'applique aussi. | 5 |
| F-PRO-36 | Scan QR code | Scanner le QR code d'un client à l'arrivée (place de parking ou retrait de véhicule). | 5 |

### 4.5 Ventes

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-PRO-40 | Demandes d'essai et offres | Accepter, refuser, proposer une autre date ou un autre prix. | 4 |
| F-PRO-41 | Réservations d'achat | Suivi des véhicules bloqués, de l'acompte et de la date limite. | 4 |
| F-PRO-42 | Conclure une vente | Confirmer le paiement du solde (en ligne ou espèces), la remise des clés et des documents. Véhicule passé à « vendu », annonces fermées. | 4 |
| F-PRO-43 | Vente hors plateforme | Déclarer qu'un véhicule a été vendu ailleurs, pour fermer l'annonce sans commission. Contrôlé par l'admin en cas de doute. | 4 |

### 4.6 Places de parking

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-PRO-50 | Zones et places | Créer des zones (ex. sous-sol, extérieur) et des places numérotées, avec type et taille (voiture, moto, utilitaire). | 5 |
| F-PRO-51 | Tarifs des places | Prix à l'heure, au jour, au mois. | 5 |
| F-PRO-52 | Occupation | Plan d'occupation en temps réel : libre, réservée, occupée, hors service. | 5 |
| F-PRO-53 | Entrées et sorties | Enregistrer l'entrée et la sortie d'un véhicule (scan ou saisie de l'immatriculation), avec dépassement facturé. | 5 |

### 4.7 Finances et tableau de bord

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-PRO-60 | Tableau de bord | Chiffre d'affaires du mois, taux d'occupation du parc, réservations du jour (départs et retours), véhicules disponibles, avis récents. | 3 |
| F-PRO-61 | Relevé des transactions | Toutes les transactions avec mode de paiement, montant brut, commission, montant net. Export CSV et PDF. | 3 |
| F-PRO-62 | Solde avec la plateforme | Deux montants séparés : ce que la plateforme doit au propriétaire (paiements en ligne) et ce que le propriétaire doit à la plateforme (commissions sur espèces). Solde net. | 3 |
| F-PRO-63 | Règlements | Historique des règlements faits avec l'admin, avec justificatifs. | 3 |
| F-PRO-64 | Abonnement | Visible seulement si l'admin a activé les abonnements : choix d'un plan mensuel aux prix fixés par l'admin, paiement, renouvellement, factures (section 9.7). | 6 |
| F-PRO-65 | Statistiques | Véhicules les plus loués, revenus par véhicule, taux d'annulation, note moyenne, vues des annonces. | 6 |

## 5. Fonctionnalités Administrateur

L'administrateur valide les parkings, modère le contenu, suit tout l'argent qui passe par la plateforme ou par les espèces, et règle les litiges.

### 5.1 Tableau de bord

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-ADM-01 | Indicateurs clés | Volume d'affaires du mois (en ligne et espèces séparés), commissions gagnées, commissions espèces non encore réglées, nombre de parkings actifs, d'annonces, de réservations, de ventes, de nouveaux clients. | 3 |
| F-ADM-02 | À traiter | Parkings en attente, annonces en modération, documents à vérifier, signalements, litiges ouverts, propriétaires en retard de règlement. | 2 |

### 5.2 Utilisateurs et parkings

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-ADM-10 | Gestion des utilisateurs | Recherche, fiche complète, historique, suspension, réactivation, réinitialisation du mot de passe. Une suspension coupe l’accès immédiatement, sans attendre l’expiration du jeton d’accès. | 2 |
| F-ADM-11 | Validation des parkings | Contrôle des documents (NINEA, RCCM, pièce d'identité), validation ou refus avec motif. Attribution du badge « vérifié ». | 2 |
| F-ADM-12 | Vérification d'identité client | Validation ou refus des pièces d'identité et permis. | 3 |
| F-ADM-13 | Suspension d'un parking | Annonces masquées, nouvelles réservations bloquées, réservations en cours maintenues. Motif obligatoire. | 2 |
| F-ADM-14 | Comptes administrateurs | Créer d'autres admins. Un super-admin seulement peut le faire. | 6 |

### 5.3 Modération

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-ADM-20 | Modération des annonces | Approuver, refuser avec motif, demander une correction. | 2 |
| F-ADM-21 | Modération des avis | Masquer un avis abusif, avec motif. | 4 |
| F-ADM-22 | Signalements | Traitement des signalements : classer sans suite, avertir, suspendre. | 4 |
| F-ADM-23 | Référentiels | Marques, modèles, catégories, villes, quartiers, équipements, motifs de litige. | 2 |

### 5.4 Finances

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-ADM-30 | Toutes les transactions | Filtres par parking, période, type (location, vente, place, abonnement, mise en avant), mode de paiement, statut. Export CSV et Excel. | 3 |
| F-ADM-31 | Taux de commission | Taux par défaut par type de transaction, et taux particulier par parking (négocié). Historique des taux. | 3 |
| F-ADM-32 | Soldes par propriétaire | Pour chaque propriétaire : montant dû par la plateforme (en ligne), montant dû à la plateforme (espèces), solde net, ancienneté de la dette. | 3 |
| F-ADM-33 | Enregistrer un règlement | Saisie d'un règlement avec le propriétaire : sens (le propriétaire paie ou la plateforme reverse), montant, moyen (espèces, Wave, Orange Money, virement), référence, justificatif, transactions soldées. | 3 |
| F-ADM-34 | Compensation | Un règlement peut compenser la dette espèces du propriétaire avec les reversements en ligne qui lui sont dus. Seul le solde net est payé. | 3 |
| F-ADM-35 | Relances et blocage | Relance automatique à J+7 d'une commission espèces impayée. Au-delà d'un plafond (ex. 200 000 FCFA) ou de 30 jours, le mode espèces est désactivé pour ce parking jusqu'au règlement. Seuils réglables. | 5 |
| F-ADM-36 | Remboursements | Lancer un remboursement total ou partiel d'un paiement en ligne. | 3 |
| F-ADM-37 | Plans d'abonnement | Activer ou désactiver le module d'abonnement (désactivé au lancement : accès gratuit pour tous). Créer les plans mensuels et fixer leurs prix, nombre d'annonces, taux de commission particulier, mises en avant offertes, période d'essai (section 9.7). | 6 |
| F-ADM-38 | Rapports | Rapport mensuel par parking et global, export PDF. | 6 |

### 5.5 Litiges et assistance

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-ADM-40 | Litiges | Lecture des deux versions, des photos d'état des lieux et des messages. Décision : remboursement total, partiel, retenue sur caution, rejet. Motif obligatoire. | 5 |
| F-ADM-41 | Messages | Lire les conversations liées à un litige ou un signalement. | 5 |

### 5.6 Paramètres et contenu

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-ADM-50 | Paramètres généraux | Frais de service client, durée de blocage d'une réservation d'achat, délai de réponse des propriétaires, seuils de dette espèces, politiques d'annulation. | 3 |
| F-ADM-51 | Pages de contenu | CGU, CGV, politique de confidentialité, FAQ, à propos, contact. | 6 |
| F-ADM-52 | Bannières | Bannières et annonces à la une sur la page d'accueil. | 6 |
| F-ADM-53 | Journal d'audit | Toute action sensible (validation, suspension, règlement, remboursement, changement de taux) est journalisée : qui, quoi, quand, avant et après. | 3 |

## 6. Vente depuis l'étranger (véhicules à expédier au Sénégal)

Un vendeur établi hors du Sénégal (Europe, États-Unis, Émirats, Chine, etc.) ouvre un établissement de type « vendeur international » et publie des véhicules livrables au Sénégal. Le client voit un prix estimé rendu Dakar (véhicule, transport, assurance, droits estimés), paie par étapes, et suit l'expédition jusqu'à la remise des clés. Le client choisit : paiement sécurisé, où l'argent reste bloqué sur la plateforme et n'est versé au vendeur qu'à des étapes prouvées, ou paiement direct au vendeur après négociation.

### 6.1 Compte vendeur international

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-INT-01 | Ouverture du compte | Pays, raison sociale, numéro d'enregistrement de l'entreprise dans son pays, pièce d'identité du gérant, justificatif d'adresse, site web, références de ventes. Validation renforcée par l'admin (documents + appel vidéo). | 8 |
| F-INT-02 | Représentant au Sénégal | Facultatif : représentant ou transitaire local (nom, téléphone, adresse). Obligatoire pour accepter les paiements en espèces. | 8 |
| F-INT-03 | Devise et moyens de paiement | Devise du vendeur (EUR, USD, AED, CNY…). Paiements acceptés : en ligne via la plateforme, virement international, espèces remises au représentant local. | 8 |
| F-INT-04 | Coordonnées de reversement | Compte bancaire international (IBAN/SWIFT) ou compte du représentant local. | 8 |
| F-INT-05 | Parkings partenaires | Le vendeur peut choisir un ou plusieurs parkings de la plateforme comme point de remise au Sénégal (voir F-INT-25). | 8 |

### 6.2 Annonces de véhicules à importer

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-INT-10 | Annonce « à importer » | Tous les champs d'une annonce de vente, plus : pays et ville où se trouve le véhicule, numéro VIN obligatoire, au moins 8 photos, vidéo facultative, rapport d'historique ou d'inspection facultatif (fichier). | 8 |
| F-INT-11 | Disponibilité | En stock à l'étranger, déjà en transit (date d'arrivée prévue à Dakar), ou sur commande (délai d'approvisionnement). | 8 |
| F-INT-12 | Prix et frais | Prix du véhicule dans la devise du vendeur, affiché aussi en FCFA. Mode de transport (conteneur partagé, conteneur dédié, roulier RoRo), coût du transport jusqu'au port de Dakar, assurance transport, incoterm proposé (FOB, CIF Dakar, rendu Dakar dédouané), délai estimé en jours. | 8 |
| F-INT-13 | Estimation des droits de douane | Calculateur indicatif à partir de la valeur, de l'âge, de la cylindrée et du type de véhicule. Les barèmes sont des paramètres saisis par l'admin. Affichage obligatoire : « estimation, le montant réel est fixé par la douane ». | 8 |
| F-INT-14 | Prix estimé rendu Dakar | Total affiché sur la fiche : véhicule + transport + assurance + droits estimés + frais de transitaire estimés + commission de service éventuelle, avec le détail. | 8 |
| F-INT-15 | Contrôle d'éligibilité | L'admin paramètre les règles d'importation (âge maximum par type de véhicule, types interdits). Une annonce qui ne les respecte pas est bloquée à la publication. | 8 |
| F-INT-16 | Recherche | Filtre « disponible au Sénégal / à importer », pays d'origine, délai maximum de livraison. | 8 |

### 6.3 Commande, paiement et suivi

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-INT-20 | Commande | Le client choisit l'incoterm et le point de remise, accepte les conditions de vente du vendeur et le contrat type de la plateforme. Une commande porte un numéro (ex. IMP-2026-000045). | 8 |
| F-INT-21 | Paiement par étapes | Acompte à la commande (30 % par défaut, réglable par le vendeur entre 10 et 50 %), solde avant l'embarquement ou à l'arrivée selon l'annonce. Droits de douane et frais de transitaire payés à part par le client, ou via la plateforme si un transitaire partenaire est utilisé. | 8 |
| F-INT-22 | Argent retenu par étapes (séquestre) | Si le client choisit le paiement sécurisé, les sommes restent chez la plateforme. En paiement direct, il paie le vendeur lui-même et la commission est due par le vendeur. Libération au vendeur par jalons : 50 % à la preuve d'embarquement (connaissement), le reste à la remise du véhicule ou 7 jours après l'arrivée à Dakar sans litige. Pourcentages réglables par l'admin. | 8 |
| F-INT-23 | Suivi d'expédition | Étapes datées avec pièces jointes : commande confirmée → préparation et inspection → au port de départ → embarqué (n° de connaissement, n° de conteneur, nom du navire) → arrivé au port de Dakar → en dédouanement → disponible → remis au client. Le vendeur ou son représentant met à jour chaque étape ; le client est notifié. | 8 |
| F-INT-24 | Documents | Facture, titre de propriété ou certificat d'immatriculation étranger, certificat de non-gage si disponible, connaissement, documents de dédouanement. Visibles par le client et l'admin. | 8 |
| F-INT-25 | Remise du véhicule | Au port, chez le transitaire, dans un parking partenaire de la plateforme, ou livraison à domicile. Remise avec état des lieux et photos, comme une location (F-PRO-32). | 8 |
| F-INT-26 | Annulation | Avant l'embarquement : annulation par le client avec retenue sur l'acompte selon les conditions affichées ; annulation par le vendeur avec remboursement à 100 %. Après l'embarquement : pas d'annulation, seulement un litige. | 8 |
| F-INT-27 | Non-conformité | À la remise, le client a 72 h pour ouvrir un litige (état différent des photos, kilométrage, documents manquants). Les fonds encore retenus sont bloqués jusqu'à la décision de l'admin. | 8 |

### 6.4 Règles propres à l'importation

| ID | Règle |
| --- | --- |
| RG-50 | Conversion en FCFA : parité fixe pour l'euro (1 EUR = 655,957 FCFA) ; taux du jour saisi par l'admin ou récupéré automatiquement pour les autres devises. Le taux est figé sur la commande au moment de l'acompte. |
| RG-51 | La commission est calculée sur le prix du véhicule seul, hors transport, assurance et droits (taux à la section 8.2). |
| RG-52 | Un vendeur international sans représentant local ne peut pas recevoir d'espèces. Avec représentant, les espèces sont remises au représentant, qui les confirme dans l'application ; la commission due suit la règle des espèces (section 8.4). |
| RG-53 | Une commande non mise à jour depuis 15 jours (hors transit maritime en cours) déclenche une alerte admin. |
| RG-54 | Le véhicule commandé passe au statut `RESERVE_A_L_ACHAT` dès l'acompte ; l'annonce est masquée. |

**Cycle de vie d'une commande** (`ImportOrderStatus`) : `ACOMPTE_EN_ATTENTE` → `CONFIRMEE` → `EN_PREPARATION` → `EMBARQUEE` → `ARRIVEE_DAKAR` → `EN_DEDOUANEMENT` → `DISPONIBLE` → `REMISE` → `TERMINEE` ; `ANNULEE` possible jusqu'à `EN_PREPARATION` ; `EN_LITIGE` possible à partir de `EMBARQUEE`.

## 7. Appels d'offres : les clients publient leur besoin

Un client publie ce qu'il cherche, et les établissements concernés lui envoient leurs offres. Il y a deux sortes de demandes : une location de plusieurs véhicules (par exemple un candidat qui a besoin de 30 véhicules pour sa campagne présidentielle, une entreprise, une ONG, un mariage, un séminaire) et un achat (un particulier qui veut un SUV avec un budget de 12 millions FCFA). Le client compare les offres et en accepte une ou plusieurs. L'offre acceptée devient une réservation de location ou une réservation d'achat ordinaire, avec les mêmes paiements (en ligne ou en espèces) et la même commission.

### 7.1 Côté demandeur

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-AO-01 | Demande de location en volume | Une ou plusieurs lignes, chacune avec : catégorie ou modèles souhaités (« ou équivalent » possible), caractéristiques (places, 4x4, climatisation, année minimum, couleur), nombre de véhicules. Pour toute la demande : dates de début et de fin, villes de départ et zones de circulation (ex. tournée nationale), avec chauffeur, carburant inclus, kilométrage illimité, budget indicatif (facultatif), offres partielles acceptées oui ou non. | 7 |
| F-AO-02 | Demande d'achat | Catégorie, marques et modèles acceptés, année minimum, kilométrage maximum, carburant, boîte, neuf ou occasion, budget maximum, véhicule à importer accepté oui ou non, délai souhaité, ville. | 7 |
| F-AO-03 | Date limite des offres | Entre 24 heures et 30 jours après la publication. | 7 |
| F-AO-04 | Profil organisation | Pour une demande au nom d'une organisation (parti ou candidat, entreprise, ONG, association, institution) : nom, type, NINEA ou récépissé, personne responsable, téléphone. Validé une fois par l'admin, réutilisable. | 7 |
| F-AO-05 | Demande confidentielle | Le nom du demandeur est caché aux établissements (affiché « Organisation vérifiée – Dakar ») jusqu'à l'acceptation d'une offre. Utile pour les campagnes électorales. | 7 |
| F-AO-06 | Offres reçues et comparateur | Liste des offres avec : prix total, prix par véhicule et par jour, quantité couverte, établissement et sa note, conditions (acompte, caution, annulation), validité. Tri et comparaison côte à côte. | 7 |
| F-AO-07 | Questions aux établissements | Messagerie liée à la demande. Une réponse peut être rendue visible à tous les établissements (questions-réponses publiques, sans nom). | 7 |
| F-AO-08 | Modifier, clore, annuler | Modification avant la date limite (les établissements sont prévenus et doivent reconfirmer leur offre), clôture anticipée, annulation avec motif. | 7 |
| F-AO-09 | Négociation | Une contre-proposition de prix par offre, que l'établissement accepte ou refuse. | 7 |
| F-AO-10 | Acceptation | Accepter une offre, ou plusieurs offres partielles pour couvrir la quantité demandée (ex. 20 véhicules chez A et 10 chez B). | 7 |
| F-AO-11 | Conversion | Une offre de location acceptée crée une réservation groupée (une réservation par véhicule, rattachées à un même dossier), avec un contrat PDF et un échéancier (acompte + solde). Une offre d'achat acceptée crée une réservation d'achat (F-CLI-33) ou une commande d'import (F-INT-20). | 7 |

### 7.2 Côté établissements

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-AO-20 | Demandes ouvertes | Liste des demandes qui correspondent à l'établissement : ville ou zone, catégories de véhicules qu'il possède, type (location, vente, import). Filtres et alerte à chaque nouvelle demande. | 7 |
| F-AO-21 | Offre de location | Pour chaque ligne : nombre de véhicules proposés, véhicules précis de son parc (avec photos) ou modèle équivalent, prix par véhicule et par jour ou prix total, ce qui est inclus (chauffeur, carburant, entretien), conditions (acompte, caution, annulation), validité de l'offre. | 7 |
| F-AO-22 | Offre de vente | Lier une annonce existante ou proposer un véhicule (photos, caractéristiques, prix). Les vendeurs internationaux peuvent proposer un véhicule à importer, avec le prix estimé rendu Dakar. | 7 |
| F-AO-23 | Contrôle de disponibilité | Le système vérifie que les véhicules proposés sont libres sur les dates au moment de l'envoi, puis à nouveau à l'acceptation. Ils ne sont bloqués qu'à l'acceptation. | 7 |
| F-AO-24 | Modifier ou retirer | Une seule offre par établissement et par demande, modifiable ou retirable jusqu'à la date limite. | 7 |
| F-AO-25 | Résultat | Notification « offre retenue » ou « non retenue ». | 7 |

### 7.3 Côté administrateur

| ID | Fonctionnalité | Détail | Lot |
| --- | --- | --- | --- |
| F-AO-30 | Modération | Les demandes de plus de 10 véhicules (seuil réglable) et les demandes d'organisation sont validées avant diffusion. Le contenu doit rester technique : slogans, propagande et messages politiques sont refusés. | 7 |
| F-AO-31 | Paramètres | Seuils de modération, durée maximum, frais de publication ou dépôt de sérieux (0 par défaut), réduction de commission pour gros volume. | 7 |
| F-AO-32 | Suivi | Demandes ouvertes, taux d'attribution, volume généré, demandes sans offre. | 7 |

### 7.4 Règles des appels d'offres

| ID | Règle |
| --- | --- |
| RG-60 | Les offres sont scellées : un établissement ne voit jamais les offres des autres. Seul le demandeur voit toutes les offres. |
| RG-61 | Une demande sans offre acceptée passe à `EXPIREE` 7 jours après sa date limite. Les offres non retenues passent à `NON_RETENUE`. |
| RG-62 | À l'acceptation, les véhicules sont bloqués dans une seule transaction (règle RG-10). Si l'un d'eux n'est plus libre, l'établissement a 24 h pour proposer un véhicule équivalent, sinon cette ligne est annulée sans frais pour le demandeur. |
| RG-63 | Une offre dont la validité est dépassée ne peut plus être acceptée. |
| RG-64 | La commission est celle de la transaction créée (location ou vente, section 8.2), avec une réduction volume possible (paramètre F-AO-31). |
| RG-65 | Toutes les organisations, et en particulier tous les candidats et partis, sont soumis aux mêmes règles, tarifs et délais. La plateforme ne met en avant aucune demande à caractère politique. |
| RG-66 | Le demandeur doit avoir une identité vérifiée (F-CLI-05) avant de publier ; une organisation doit être validée (F-AO-04). |

**Cycle de vie d'une demande** (`TenderStatus`) : `BROUILLON` → `EN_MODERATION` (si besoin) → `OUVERTE` → `EN_EVALUATION` (date limite passée) → `ATTRIBUEE` ou `PARTIELLEMENT_ATTRIBUEE` ; `CLOTUREE_SANS_SUITE`, `ANNULEE` ou `EXPIREE` sinon.

**Cycle de vie d'une offre** (`BidStatus`) : `SOUMISE` → `MODIFIEE` (à reconfirmer si la demande change) → `ACCEPTEE` ou `NON_RETENUE` ; `RETIREE` par l'établissement ; `EXPIREE` à la fin de sa validité.

## 8. Paiements et commissions

Pour chaque transaction, le client choisit entre deux façons de payer. Avec le **paiement sécurisé**, il paie en ligne et l'argent reste bloqué sur la plateforme jusqu'à ce que le service soit rendu, puis il est libéré à l'établissement, moins la commission. Avec le **paiement direct**, il négocie et paie l'établissement lui-même (espèces, mobile money, virement), et l'établissement doit la commission à la plateforme. L'admin solde ensuite ces montants avec chaque établissement par des règlements. Le taux de commission est toujours fixé par l'admin.

### 8.1 Modes de paiement

| Mode | Qui reçoit l'argent | Quand l'établissement est payé | Confirmation | Commission |
| --- | --- | --- | --- | --- |
| Paiement sécurisé (Wave, Orange Money, Free Money, carte) | La plateforme, via l'agrégateur : l'argent est bloqué | À la libération des fonds (section 8.7), puis au règlement | Automatique, par webhook de l'agrégateur | Retenue par la plateforme avant le versement |
| Paiement direct (espèces, mobile money ou virement à l'établissement) | L'établissement | Tout de suite | Manuelle : l'établissement saisit le montant reçu (F-PRO-34), le client confirme | Due par l'établissement à la plateforme |
| Mixte : acompte sécurisé + solde direct | Les deux | Acompte à la libération, solde tout de suite | Automatique pour l'acompte, manuelle pour le solde | Calculée sur le total ; retenue d'abord sur l'acompte, le reste est dû par l'établissement |

Chaque établissement indique s'il accepte le paiement direct (F-PRO-02) et peut exiger un acompte sécurisé pour les paiements directs (0 % par défaut, réglable de 0 à 50 %). L'admin peut activer ou désactiver chaque mode pour toute la plateforme (section 9.7) et couper le paiement direct à un établissement en retard de règlement (F-ADM-35). En paiement direct, le client peut négocier : le prix final est saisi par l'établissement, confirmé par le client, et la commission se calcule sur ce prix. Dans le code, `ESPECES` et `EN_ATTENTE_ESPECES` désignent tout paiement direct ; le canal réel (espèces, Wave, virement) est enregistré dans `channel`.

### 8.2 Commissions fixées par l'admin

Aucun taux n'est écrit dans le code : l'admin fixe chaque taux (F-ADM-31), par type de transaction et, s'il le veut, par établissement. Les valeurs ci-dessous sont seulement des exemples pour remplir la base au démarrage. Le taux appliqué est figé sur la transaction au moment de sa création.

| Type de transaction | Base de calcul | Exemple de valeur initiale |
| --- | --- | --- |
| Location de véhicule | Montant de la location hors caution | 10 % |
| Vente de véhicule | Prix de vente final | 3 % (plafond réglable, ex. 500 000 FCFA) |
| Location de place | Montant de la location | 10 % |
| Abonnement et mise en avant | — | 100 % plateforme |
| Frais de service client | Ajoutés au total payé par le client | 0 % (réglable) |
| Vente internationale (import) | Prix du véhicule seul, hors transport, assurance et droits | 5 % |
| Transaction issue d'un appel d'offres | Selon la transaction créée (location ou vente) | Taux de location ou de vente, réduction volume réglable |

La caution n'entre jamais dans la commission. Elle est encaissée et rendue directement par le parking (espèces ou mobile money au guichet), et le système enregistre seulement son montant, son encaissement et sa restitution.

### 8.3 Exemple chiffré

Location de 3 jours à 25 000 FCFA, soit 75 000 FCFA, avec un taux de commission de 10 % (exemple : le vrai taux est fixé par l'admin).

| Cas | Le client paie | La plateforme garde | Le propriétaire reçoit | Solde créé |
| --- | --- | --- | --- | --- |
| Paiement sécurisé (Wave) | 75 000 à la plateforme | 7 500 | 67 500, à la libération des fonds | Plateforme doit 67 500 au propriétaire |
| Paiement direct (espèces) | 75 000 au parking | 0 pour l'instant | 75 000 tout de suite | Propriétaire doit 7 500 à la plateforme |
| Acompte 20 % sécurisé + solde direct | 15 000 en ligne + 60 000 en espèces | 7 500 sur l'acompte | 7 500 (reste de l'acompte) + 60 000 en espèces | Plateforme doit 7 500 au propriétaire |

**Compensation :** si, sur le mois, la plateforme doit 67 500 FCFA à un propriétaire et que ce propriétaire doit 22 500 FCFA de commissions espèces, l'admin enregistre un seul règlement : la plateforme verse 45 000 FCFA et les deux soldes passent à zéro.

### 8.4 Déroulement d'un paiement direct

1. Le client choisit « Payer directement l'établissement ». La réservation est créée avec un paiement au statut `EN_ATTENTE_ESPECES`.
2. Le parking confirme la réservation (automatiquement ou manuellement). Le calendrier est bloqué.
3. Le client se présente et paie. Le gestionnaire saisit « Espèces reçues » avec le montant. Le paiement passe à `ENCAISSE`.
4. Le système crée une ligne de commission `DUE_PAR_PROPRIETAIRE`, envoie le reçu au client et notifie le propriétaire de sa nouvelle dette.
5. Le client reçoit une demande de confirmation « Avez-vous bien payé X FCFA ? ». Un « non » ouvre automatiquement un litige.
6. L'admin et le propriétaire soldent la dette par un règlement (F-ADM-33). La commission passe à `REGLEE`.

Si le client ne se présente pas dans le délai (2 h après l'heure de début, réglable), le parking peut marquer la réservation `NON_PRESENTE`. Aucune commission n'est due. Après 2 absences, le client ne peut plus choisir les espèces sans acompte.

### 8.5 Contrôles contre la fraude sur les paiements directs

- Une transaction terminée (véhicule rendu, vente conclue) sans encaissement confirmé sous 24 h apparaît dans les alertes admin.
- La confirmation du client (étape 5) sert de preuve croisée.
- Une vente déclarée « hors plateforme » (F-PRO-43) après une demande d'essai ou une offre d'un client de la plateforme est signalée à l'admin.
- Les prix déclarés à la conclusion d'une vente qui sont inférieurs de plus de 20 % au prix affiché sont signalés.

### 8.6 Paiement en ligne : intégration

- Un agrégateur unique couvre Wave, Orange Money, Free Money et la carte : PayDunya ou CinetPay (choix à confirmer, compte marchand à ouvrir).
- Le backend expose une interface `PaymentGateway` avec une implémentation par agrégateur et une implémentation `MockPaymentGateway` pour le développement et les tests.
- Chaque paiement a une référence unique et une clé d'idempotence. Le webhook vérifie la signature, puis le statut auprès de l'agrégateur, avant de valider.
- Un paiement en ligne non confirmé sous 15 minutes est annulé et le calendrier est libéré.
- Les reversements aux propriétaires sont faits par l'admin (règlements), pas automatiquement, en version 1.

> Schéma : paiement sécurisé (client → plateforme, argent bloqué → libération moins la commission) et paiement direct (client → établissement → commission due à la plateforme), les deux soldés par un règlement de l'admin avec compensation.

En ligne, la plateforme doit de l'argent au propriétaire ; en espèces, c'est le propriétaire qui doit la commission. Le règlement de l'admin compense les deux.

### 8.7 Libération des fonds bloqués (paiement sécurisé)

L'argent d'un paiement sécurisé reste bloqué jusqu'à l'événement ci-dessous, puis devient un reversement `A_REVERSER` que l'admin paie au règlement suivant. Le client voit l'état des fonds sur sa réservation ou sa commande : bloqués, libérés, remboursés. Un litige ouvert bloque les fonds jusqu'à la décision de l'admin.

| Transaction | Les fonds sont libérés à l'établissement |
| --- | --- |
| Location de véhicule | Au check-out. Pour une location de plus de 7 jours : 50 % 24 h après le check-in, le reste au check-out (réglable par l'admin) |
| Location de place | À la fin de la période ; chaque mois pour un abonnement mensuel |
| Vente locale | À la remise des clés confirmée par le client, ou 72 h après la remise déclarée par l'établissement sans contestation |
| Vente internationale | Par jalons (F-INT-22) |
| Transaction issue d'un appel d'offres | Selon le type de transaction créée, en suivant l'échéancier du contrat |

## 9. Règles de gestion et cycles de vie

Ces règles sont la référence des tests métier : chaque règle RG-xx doit avoir au moins un test automatisé côté backend.

### 9.1 Règles générales

| ID | Règle |
| --- | --- |
| RG-01 | Les montants sont en FCFA (XOF), entiers, sans décimales, stockés en `BIGINT`. Les arrondis de commission se font à l'unité inférieure. |
| RG-02 | Les dates sont stockées en UTC et affichées dans le fuseau Africa/Dakar. |
| RG-03 | Un numéro de téléphone et une immatriculation sont uniques sur toute la plateforme. |
| RG-04 | Un parking non validé ou suspendu n'a aucune annonce visible. |
| RG-05 | Toute suppression métier est logique (champ `deleted_at`), jamais physique, pour les entités liées à une transaction. |

### 9.2 Location

| ID | Règle |
| --- | --- |
| RG-10 | Deux réservations actives d'un même véhicule ne peuvent pas se chevaucher, marge de préparation comprise (2 h par défaut, réglable par parking). Contrainte d'exclusion PostgreSQL sur un intervalle `tstzrange` + verrou en transaction. |
| RG-11 | Statuts actifs qui bloquent le calendrier : `EN_ATTENTE_PAIEMENT`, `EN_ATTENTE_CONFIRMATION`, `CONFIRMEE`, `EN_COURS`. Les périodes de maintenance bloquent aussi. |
| RG-12 | Durée facturée = nombre de tranches de 24 h entamées. Minimum 1 jour, maximum fixé par l'annonce (30 jours par défaut). |
| RG-13 | Tarif : si la durée ≥ 30 jours et un prix mensuel existe, il s'applique au prorata ; sinon si ≥ 7 jours et un prix hebdomadaire existe, idem ; sinon prix par jour. Un tarif saisonnier remplace le prix par jour sur ses dates. |
| RG-14 | Conditions du conducteur (location sans chauffeur) : âge minimum 21 ans et permis depuis 2 ans par défaut, identité vérifiée. Sans effet pour une location avec chauffeur. |
| RG-15 | Retard au retour : tolérance de 59 minutes, puis chaque heure entamée est facturée 1/8 du prix par jour, plafonné à un jour par tranche de 24 h. |
| RG-16 | Kilométrage au-delà du forfait (jours × km inclus par jour) facturé au prix du km supplémentaire de l'annonce. |
| RG-17 | Les frais supplémentaires du check-out (retard, km, carburant, dégâts) sont payés en espèces, en ligne ou retenus sur la caution. Ils entrent dans la base de commission, sauf les dégâts. |
| RG-18 | En confirmation manuelle, sans réponse du parking sous 24 h (ou avant le début si plus tôt), la réservation expire et le paiement en ligne est remboursé à 100 %. |

### 9.3 Annulation

| Politique | Annulation par le client | Remboursement |
| --- | --- | --- |
| Souple | Jusqu'à 24 h avant le début | 100 % |
| Souple | Moins de 24 h avant | 50 % |
| Modérée | Jusqu'à 5 jours avant | 100 % |
| Modérée | Moins de 5 jours avant | 50 % |
| Stricte | Jusqu'à 7 jours avant | 50 % |
| Stricte | Moins de 7 jours avant | 0 % |

- RG-20 : une annulation par le parking rembourse toujours 100 % au client. Au-delà de 3 annulations par le parking en 30 jours, l'admin est alerté.
- RG-21 : la commission suit le montant non remboursé (elle est recalculée sur ce que le parking garde).
- RG-22 : pour une réservation en espèces annulée, aucun montant n'est dû et aucune commission n'est créée.

### 9.4 Vente

| ID | Règle |
| --- | --- |
| RG-30 | Un seul client à la fois peut bloquer un véhicule en vente. Blocage de 72 h par défaut (réglable par l'admin et par le parking, maximum 7 jours). |
| RG-31 | À l'expiration du blocage sans conclusion, le véhicule redevient disponible. L'acompte en ligne est remboursé si le parking n'a pas conclu, et conservé par le parking si le client s'est désisté (selon les conditions affichées). |
| RG-32 | Une vente conclue ferme toutes les annonces du véhicule, annule ses réservations de location futures (remboursement 100 %) et passe le véhicule au statut `VENDU`. Le parking est prévenu des réservations concernées avant de conclure. |
| RG-33 | Le prix final saisi à la conclusion sert de base à la commission (RG-01, section 8.2). |

### 9.5 Avis

- RG-40 : un avis par transaction terminée, déposé dans les 30 jours. Modifiable pendant 48 h.
- RG-41 : la note d'un parking est la moyenne de ses avis visibles, recalculée à chaque nouvel avis.

### 9.6 Cycles de vie

**Réservation de location** (`ReservationStatus`)

| De | Événement | Vers | Par |
| --- | --- | --- | --- |
| — | Création avec paiement en ligne | `EN_ATTENTE_PAIEMENT` | Client |
| — | Création en espèces, confirmation manuelle | `EN_ATTENTE_CONFIRMATION` | Client |
| — | Création en espèces, confirmation automatique | `CONFIRMEE` | Client |
| `EN_ATTENTE_PAIEMENT` | Paiement confirmé (webhook), confirmation automatique | `CONFIRMEE` | Système |
| `EN_ATTENTE_PAIEMENT` | Paiement confirmé, confirmation manuelle | `EN_ATTENTE_CONFIRMATION` | Système |
| `EN_ATTENTE_PAIEMENT` | 15 min sans paiement ou échec | `EXPIREE` | Système |
| `EN_ATTENTE_CONFIRMATION` | Acceptation | `CONFIRMEE` | Parking |
| `EN_ATTENTE_CONFIRMATION` | Refus ou 24 h sans réponse | `REFUSEE` / `EXPIREE` | Parking / Système |
| `CONFIRMEE` | Annulation | `ANNULEE_CLIENT` / `ANNULEE_PARKING` | Client / Parking |
| `CONFIRMEE` | Check-in | `EN_COURS` | Parking |
| `CONFIRMEE` | Absence 2 h après le début | `NON_PRESENTE` | Parking |
| `CONFIRMEE` | Location restée confirmée 24 h (réglage `rental.unfinished_alert_hours`) après la fin prévue : l'administrateur juge qu'elle a eu lieu, avec un motif (décision du 23/12/2026) | `TERMINEE` | Administrateur |
| `CONFIRMEE` | Même situation : l'administrateur juge qu'elle n'a pas eu lieu, avec un motif ; client remboursé à 100 %, aucune commission (décision du 23/12/2026) | `ANNULEE_PARKING` | Administrateur |
| `EN_COURS` | Check-out | `TERMINEE` | Parking |
| `EN_COURS` / `TERMINEE` | Ouverture d'un litige | `EN_LITIGE` | Client / Parking |
| `EN_LITIGE` | Décision de l'admin | `TERMINEE` | Admin |

**Parking** : `EN_ATTENTE_VALIDATION` → `VALIDE` ou `REFUSE` ; `VALIDE` ↔ `SUSPENDU` (admin) ; `REFUSE` → `EN_ATTENTE_VALIDATION` après correction.

**Annonce** : `BROUILLON` → `EN_MODERATION` → `PUBLIEE` ou `REFUSEE` ; `PUBLIEE` ↔ `SUSPENDUE` (parking, admin ou assurance expirée) ; `PUBLIEE` → `ARCHIVEE` (vente conclue, véhicule retiré).

**Réservation d'achat** : `DEMANDEE` → `ACOMPTE_EN_ATTENTE` (si acompte en ligne) → `BLOQUEE` → `CONCLUE` ; `BLOQUEE` → `EXPIREE` ou `ANNULEE`.

**Paiement** : `INITIE` → `SUCCES` ou `ECHOUE` ou `ANNULE` (en ligne) ; `EN_ATTENTE_ESPECES` → `ENCAISSE` ou `ANNULE` (espèces) ; `SUCCES` / `ENCAISSE` → `REMBOURSE` ou `PARTIELLEMENT_REMBOURSE`.

**Commission** : `RETENUE` (en ligne, déjà chez la plateforme) ou `DUE_PAR_PROPRIETAIRE` (espèces) → `REGLEE` ; tout statut → `ANNULEE` si la transaction est annulée ou remboursée.

**Reversement** : `A_REVERSER` → `REVERSE` (par un règlement).

### 9.7 Fonctionnalités activables et abonnements

L'admin active ou désactive chaque module depuis ses paramètres, sans redéploiement. Les drapeaux sont stockés dans `settings` (clé `feature.<nom>.enabled`), lus par le backend avec un cache court, et exposés au frontend par `GET /public/features`, qui masque les écrans d'un module désactivé. L'admin les modifie par `GET` / `PUT /admin/features` (réservé à l'administrateur ; le `PUT` reçoit l'état des six modules, refuse avec `PAYMENT_MODE_REQUIRED` (409) de désactiver les deux modes de paiement, journalise la modification et vide le cache). Une route d'un module désactivé répond `404 FEATURE_DISABLED` (annotation `@RequiresFeature`) : la fermeture est faite côté API, pas seulement masquée dans Angular. Ce mécanisme est construit dès le lot 1.

| Module (clé) | État au lancement | Quand il est désactivé |
| --- | --- | --- |
| `subscriptions` (abonnements des établissements) | Désactivé | Accès gratuit à l'espace établissement pour tous |
| `promotions` (mises en avant payantes) | Désactivé | Aucun achat de mise en avant |
| `tenders` (appels d'offres) | Activé à partir du lot 7 | Écrans et API des appels d'offres fermés |
| `imports` (vente internationale) | Activé à partir du lot 8 | Aucune annonce à importer |
| `payment.secure` (paiement sécurisé) | Activé | Seul le paiement direct est proposé |
| `payment.direct` (paiement direct) | Activé | Seul le paiement sécurisé est proposé |

Au moins un des deux modes de paiement reste toujours actif : le backend refuse de désactiver le dernier.

| ID | Règle des abonnements |
| --- | --- |
| RG-70 | L'admin crée les plans mensuels et fixe tous leurs prix ; aucun prix n'est écrit dans le code. Un plan a : nom, prix par mois en FCFA, nombre maximum d'annonces, taux de commission particulier (facultatif), mises en avant offertes, durée d'essai gratuite. |
| RG-71 | Quand l'admin active les abonnements, il choisit une date d'effet (au moins 30 jours plus tard par défaut). Tous les établissements sont prévenus ; rien ne change avant cette date. |
| RG-72 | Après la date d'effet, un établissement sans abonnement actif a un délai de grâce (7 jours par défaut). Ensuite ses annonces sont masquées et il ne peut plus publier ni répondre aux appels d'offres. Les réservations en cours et les règlements continuent. |
| RG-73 | L'abonnement se paie en ligne, ou directement à l'admin qui l'enregistre. Renouvellement mensuel, rappels à J-7 et J-1. |
| RG-74 | Si l'admin désactive les abonnements, tous les établissements retrouvent l'accès gratuit tout de suite et les abonnements en cours ne sont plus facturés. |
| RG-75 | L'admin peut offrir des mois gratuits à un établissement ; le motif est enregistré dans le journal d'audit. |

## 10. Modèle de données

La base est PostgreSQL 16, avec des tables en `snake_case`, des clés primaires `UUID`, et sur chaque table `created_at`, `updated_at`, `created_by`, `version` (verrou optimiste JPA). Le schéma est géré uniquement par des migrations Flyway, jamais par `ddl-auto`.

### 10.1 Comptes et parkings

| Entité (table) | Attributs principaux | Relations |
| --- | --- | --- |
| `User` (`users`) | first\_name, last\_name, phone (unique), email (unique, facultatif), password\_hash, avatar\_url, city, birth\_date, locale, status (ACTIF, SUSPENDU, SUPPRIME), phone\_verified, identity\_verified, no\_show\_count | N rôles ; 0..N parkings (propriétaire) |
| `UserRole` (`user_roles`) | user\_id, role (CLIENT, OWNER, MANAGER, ADMIN, SUPER\_ADMIN) | User |
| `IdentityDocument` (`identity_documents`) | user\_id, type (CNI, PASSEPORT, PERMIS), number, issued\_at, expires\_at, file\_url, status (EN\_ATTENTE, VALIDE, REFUSE), reviewed\_by, reject\_reason | User |
| `OtpCode` (`otp_codes`) | target, code\_hash, purpose (INSCRIPTION, MOT\_DE\_PASSE, SIGNATURE), expires\_at, attempts | — |
| `RefreshToken` (`refresh_tokens`) | user\_id, token\_hash, expires\_at, revoked | User |
| `Parking` (`parkings`) | owner\_id, type (PARKING, CONCESSION, AGENCE\_LOCATION, VENDEUR\_INTERNATIONAL), country, name, slug (unique), description, ninea, rccm, phone, address, city\_id, district\_id, latitude, longitude, logo\_url, banner\_url, status, verified, accepts\_cash, cash\_deposit\_percent, auto\_confirm, cancellation\_policy, prep\_buffer\_minutes, commission\_rate\_override, rating\_avg, rating\_count | User (propriétaire) ; N véhicules, places, gestionnaires |
| `ParkingDocument` (`parking_documents`) | parking\_id, type (NINEA, RCCM, CNI\_GERANT, AUTRE), file\_url, status | Parking |
| `ParkingOpeningHours` (`parking_opening_hours`) | parking\_id, day\_of\_week, opens\_at, closes\_at, closed | Parking |
| `ParkingManager` (`parking_managers`) | parking\_id, user\_id, active | Parking, User |
| `RentalPolicy` (`rental_policies`) | parking\_id, default\_deposit, min\_driver\_age, min\_license\_years, km\_included\_per\_day, extra\_km\_price | Parking (1-1) |
| `PayoutAccount` (`payout_accounts`) | owner\_id, method (WAVE, ORANGE\_MONEY, FREE\_MONEY, VIREMENT), account\_number, holder\_name | User |

### 10.2 Véhicules, annonces et places

| Entité (table) | Attributs principaux | Relations |
| --- | --- | --- |
| `Brand`, `Model` (`brands`, `models`) | name ; brand\_id, name, category | Référentiel |
| `City`, `District` (`cities`, `districts`) | name ; city\_id, name | Référentiel |
| `Vehicle` (`vehicles`) | parking\_id, model\_id, version, year, plate\_number (unique), vin, color, fuel (ESSENCE, DIESEL, HYBRIDE, ELECTRIQUE), gearbox (MANUELLE, AUTOMATIQUE), seats, doors, mileage, air\_conditioning, category, status | Parking ; N photos, documents, équipements, annonces |
| `VehiclePhoto` (`vehicle_photos`) | vehicle\_id, url, position, is\_main | Vehicle |
| `VehicleDocument` (`vehicle_documents`) | vehicle\_id, type (CARTE\_GRISE, ASSURANCE, VISITE\_TECHNIQUE), file\_url, expires\_at, status | Vehicle |
| `Equipment`, `VehicleEquipment` | name ; vehicle\_id, equipment\_id | Vehicle |
| `MaintenancePeriod` (`maintenance_periods`) | vehicle\_id, period (`tstzrange`), reason | Vehicle |
| `Listing` (`listings`) | vehicle\_id, type (LOCATION, VENTE), title, description, status, published\_at, views\_count, featured\_until | Vehicle |
| `RentalTerms` (`rental_terms`) | listing\_id, price\_per\_day, price\_per\_week, price\_per\_month, chauffeur\_price\_per\_day, chauffeur\_available, deposit, min\_days, max\_days | Listing (1-1) |
| `SaleTerms` (`sale_terms`) | listing\_id, price, negotiable, condition (NEUF, OCCASION), warranty\_months, maintenance\_history, deposit\_amount | Listing (1-1) |
| `ListingOption` (`listing_options`) | listing\_id, name, price, pricing\_unit (PAR\_JOUR, FORFAIT) | Listing |
| `SeasonalPrice` (`seasonal_prices`) | listing\_id, label, period (`daterange`), price\_per\_day | Listing |
| `ParkingZone` (`parking_zones`) | parking\_id, name | Parking |
| `ParkingSpot` (`parking_spots`) | zone\_id, number, type (COUVERTE, EXTERIEURE, GARDIENNEE), size (MOTO, VOITURE, UTILITAIRE), price\_per\_hour, price\_per\_day, price\_per\_month, status | ParkingZone |

### 10.3 Transactions

| Entité (table) | Attributs principaux | Relations |
| --- | --- | --- |
| `Reservation` (`reservations`) | reference (unique, RES-AAAA-NNNNNN), client\_id, listing\_id, vehicle\_id, parking\_id, period (`tstzrange`), with\_chauffeur, status, payment\_mode (EN\_LIGNE, ESPECES, MIXTE), base\_amount, options\_amount, discount\_amount, service\_fee, extra\_fees, total\_amount, deposit\_amount, deposit\_status (NON\_PERCUE, PERCUE, RENDUE, RETENUE\_PARTIELLE), commission\_rate, cancelled\_at, cancel\_reason, created\_by\_counter | Client, Listing, Vehicle, Parking ; N options, paiements ; 0..2 états des lieux |
| `SpotBooking` (`spot_bookings`) | reference, client\_id, spot\_id, parking\_id, period, plate\_number, unit (HEURE, JOUR, MOIS), status, payment\_mode, total\_amount, commission\_rate, qr\_token, entered\_at, exited\_at | Client, ParkingSpot |
| `PurchaseReservation` (`purchase_reservations`) | reference, client\_id, listing\_id, vehicle\_id, parking\_id, status, offered\_price, final\_price, deposit\_amount, payment\_mode, hold\_until, concluded\_at | Client, Listing |
| `TestDriveRequest` (`test_drive_requests`) | client\_id, listing\_id, proposed\_at, confirmed\_at, status | Client, Listing |
| `PriceOffer` (`price_offers`) | client\_id, listing\_id, amount, counter\_amount, status | Client, Listing |
| `Inspection` (`inspections`) | reservation\_id, type (DEPART, RETOUR), mileage, fuel\_level (0 à 8), notes, damages (JSON), signed\_by\_client\_at, performed\_by | Reservation ; N photos |
| `InspectionPhoto` (`inspection_photos`) | inspection\_id, url, angle | Inspection |

Une transaction (réservation de location, de place ou d'achat) est rattachée aux paiements et commissions par `transaction_type` + `transaction_id`.

### 10.4 Argent

| Entité (table) | Attributs principaux | Relations |
| --- | --- | --- |
| `Payment` (`payments`) | reference (unique), transaction\_type (LOCATION, PLACE, VENTE, ABONNEMENT, MISE\_EN\_AVANT, FRAIS), transaction\_id, payer\_id, parking\_id, purpose (ACOMPTE, TOTAL, SOLDE, FRAIS\_SUPPLEMENTAIRES), mode (EN\_LIGNE, ESPECES), provider (PAYDUNYA, CINETPAY, MOCK, null), channel (WAVE, ORANGE\_MONEY, FREE\_MONEY, CARTE, ESPECES), amount, status, provider\_ref, idempotency\_key, received\_by, received\_at, client\_confirmed | Parking ; N remboursements |
| `Refund` (`refunds`) | payment\_id, amount, reason, status, provider\_ref, requested\_by | Payment |
| `PaymentWebhookEvent` (`payment_webhook_events`) | provider, event\_id (unique), payload (JSONB), processed\_at, error | — |
| `Commission` (`commissions`) | parking\_id, owner\_id, transaction\_type, transaction\_id, base\_amount, rate, amount, direction (RETENUE, DUE\_PAR\_PROPRIETAIRE), status, settlement\_id | Parking ; Règlement |
| `Payout` (`payouts`) | parking\_id, owner\_id, payment\_id, amount (part propriétaire d'un paiement en ligne), status (A\_REVERSER, REVERSE), settlement\_id | Payment, Règlement |
| `Settlement` (`settlements`) | reference, owner\_id, direction (PROPRIETAIRE\_PAIE, PLATEFORME\_PAIE, COMPENSE), commissions\_total, payouts\_total, net\_amount, method, external\_ref, proof\_url, settled\_at, recorded\_by, notes | Propriétaire ; N commissions, N reversements |
| `CommissionRate` (`commission_rates`) | transaction\_type, parking\_id (null = par défaut), rate, valid\_from, valid\_to | — |
| `SubscriptionPlan`, `Subscription` | name, price\_per\_month, max\_listings, commission\_discount, featured\_credits ; owner\_id, plan\_id, starts\_at, ends\_at, status | User |
| `Promotion` (`promotions`) | listing\_id, type (A\_LA\_UNE, TETE\_DE\_LISTE, URGENT), starts\_at, ends\_at, payment\_id | Listing |

### 10.5 Interactions et système

| Entité (table) | Attributs principaux | Relations |
| --- | --- | --- |
| `Review` (`reviews`) | author\_id, parking\_id, listing\_id, transaction\_type, transaction\_id (unique avec author), rating (1-5), comment, owner\_reply, hidden, hidden\_reason | User, Parking |
| `Favorite` (`favorites`) | user\_id, listing\_id (unique ensemble) | User, Listing |
| `SavedSearch` (`saved_searches`) | user\_id, criteria (JSONB), notify | User |
| `Conversation`, `Message` | parking\_id, client\_id, listing\_id, reservation\_id ; conversation\_id, sender\_id, body, attachment\_url, read\_at | User, Parking |
| `Report` (`reports`) | reporter\_id, target\_type (ANNONCE, PARKING, AVIS, UTILISATEUR), target\_id, reason, details, status, handled\_by | User |
| `Dispute` (`disputes`) | reference, opened\_by, transaction\_type, transaction\_id, reason, description, status (OUVERT, EN\_EXAMEN, RESOLU, REJETE), decision, refund\_amount, deposit\_retained, decided\_by, decided\_at | User ; N pièces jointes |
| `Notification` (`notifications`) | user\_id, type, title, body, link, channels, read\_at | User |
| `NotificationPreference` | user\_id, type, sms, email, in\_app | User |
| `AuditLog` (`audit_logs`) | actor\_id, action, entity\_type, entity\_id, before (JSONB), after (JSONB), ip, created\_at | — |
| `Setting` (`settings`) | key (unique), value, type, description | — |
| `ContentPage` (`content_pages`) | slug, title, body, published | — |

### 10.6 Contraintes clés

- Contrainte d'exclusion sur `reservations` : `EXCLUDE USING gist (vehicle_id WITH =, period WITH &&) WHERE (status IN ('EN_ATTENTE_PAIEMENT','EN_ATTENTE_CONFIRMATION','CONFIRMEE','EN_COURS'))` (extension `btree_gist`). Même principe sur `spot_bookings` (spot\_id) et `maintenance_periods`. La marge de préparation est ajoutée à la fin de `period` au moment de l'insertion.
- Index : `listings(status, type)`, `vehicles(parking_id, status)`, `parkings(city_id, status)`, index GiST sur `period`, index de recherche texte (`pg_trgm`) sur titres et modèles.
- Une seule `PurchaseReservation` au statut `BLOQUEE` par véhicule (index unique partiel).

### 10.7 Vente internationale et appels d'offres

Deux modules backend s'ajoutent : `importation/` et `tender/`, avec leurs écrans dans les espaces client, propriétaire et admin.

| Entité (table) | Attributs principaux | Relations |
| --- | --- | --- |
| `ForeignSellerProfile` (`foreign_seller_profiles`) | parking\_id, country, company\_number, currency, local\_rep\_name, local\_rep\_phone, local\_rep\_address, accepts\_cash\_via\_rep, verification\_status | Parking de type VENDEUR\_INTERNATIONAL (1-1) |
| `ImportListingDetails` (`import_listing_details`) | listing\_id, origin\_country, origin\_city, availability (EN\_STOCK, EN\_TRANSIT, SUR\_COMMANDE), eta\_date, vehicle\_price\_foreign, currency, shipping\_method (CONTENEUR\_PARTAGE, CONTENEUR\_DEDIE, RORO), shipping\_cost, insurance\_cost, incoterm (FOB, CIF, RENDU\_DEDOUANE), estimated\_customs, estimated\_forwarder\_fees, estimated\_days, history\_report\_url | Listing (1-1) |
| `ExchangeRate` (`exchange_rates`) | currency, rate\_to\_xof, valid\_on, source | — |
| `CustomsRule` (`customs_rules`) | vehicle\_type, max\_age\_years, rate\_parameters (JSONB), valid\_from, active | Paramètres admin |
| `ImportOrder` (`import_orders`) | reference (IMP-AAAA-NNNNNN), client\_id, listing\_id, vehicle\_id, parking\_id, status, incoterm, delivery\_point (PORT, TRANSITAIRE, PARKING\_PARTENAIRE, DOMICILE), delivery\_parking\_id, vehicle\_price\_xof, shipping\_xof, insurance\_xof, exchange\_rate, deposit\_amount, balance\_due\_at (AVANT\_EMBARQUEMENT, A\_L\_ARRIVEE), commission\_rate | Client, Listing, Parking |
| `ShipmentEvent` (`shipment_events`) | import\_order\_id, step, occurred\_at, bill\_of\_lading, container\_number, vessel\_name, notes, attachment\_url, recorded\_by | ImportOrder |
| `ImportDocument` (`import_documents`) | import\_order\_id, type (FACTURE, TITRE, CONNAISSEMENT, DEDOUANEMENT, AUTRE), file\_url | ImportOrder |
| `EscrowMilestone` (`escrow_milestones`) | import\_order\_id, step (EMBARQUEMENT, REMISE, DELAI\_SANS\_LITIGE), percent, amount, status (EN\_ATTENTE, LIBERE, BLOQUE), released\_at, payout\_id | ImportOrder, Payout |
| `Organization` (`organizations`) | owner\_user\_id, name, type (PARTI\_CANDIDAT, ENTREPRISE, ONG, ASSOCIATION, INSTITUTION, AUTRE), registration\_number, contact\_name, contact\_phone, status | User |
| `Tender` (`tenders`) | reference (AO-AAAA-NNNNNN), type (LOCATION, ACHAT), requester\_id, organization\_id, confidential, title, description, start\_at, end\_at, cities (JSONB), zones, with\_chauffeur, fuel\_included, unlimited\_km, budget\_max, allow\_partial, import\_accepted, deadline\_at, status | User, Organization ; N lignes, N offres |
| `TenderLine` (`tender_lines`) | tender\_id, category, preferred\_models (JSONB), specs (JSONB), quantity | Tender |
| `Bid` (`bids`) | tender\_id, parking\_id, status, total\_amount, deposit\_percent, conditions, valid\_until, counter\_amount, submitted\_at | Tender, Parking |
| `BidLine` (`bid_lines`) | bid\_id, tender\_line\_id, quantity, unit\_price\_per\_day, line\_total, inclusions | Bid, TenderLine |
| `BidVehicle` (`bid_vehicles`) | bid\_line\_id, vehicle\_id ou listing\_id, proposed\_description | BidLine |
| `GroupReservation` (`group_reservations`) | reference, tender\_id, bid\_id, client\_id, parking\_id, total\_amount, deposit\_amount, schedule (JSONB), contract\_url, status | N réservations (`reservations.group_id`) |

Contraintes : une seule offre active par couple (`tender_id`, `parking_id`) ; la somme des quantités acceptées d'une ligne ne dépasse pas la quantité demandée ; les réservations créées par une offre respectent la contrainte d'exclusion de la section 10.6.

## 11. API REST

L'API est préfixée `/api/v1`, en JSON, documentée automatiquement en OpenAPI 3 (springdoc, page `/swagger-ui`). Les listes sont paginées (`page`, `size`, `sort`) et renvoient `{content, page, size, totalElements, totalPages}`. Les erreurs suivent le format RFC 7807 (`application/problem+json`) avec un `code` métier (ex. `RESERVATION_OVERLAP`).

Les préfixes indiquent le rôle : `/public` sans connexion, `/me` utilisateur connecté, `/owner` propriétaire ou gestionnaire (avec `parkingId` contrôlé), `/admin` administrateur.

### 11.1 Authentification et compte

| Méthode | Chemin | Description |
| --- | --- | --- |
| GET | `/public/registration-options` | Pays couverts par SMS, longueur minimale du mot de passe, longueur du code |
| GET | `/public/profile-options` | Langues proposées, taille maximale d’une photo |
| GET | `/public/avatars/{fichier}` | Photos de profil |
| POST | `/auth/register` | Inscription, envoie un OTP |
| POST | `/auth/verify-otp` | Valide le téléphone (SMS) ou l'adresse e-mail |
| POST | `/auth/resend-otp` | Nouvel envoi du code d'inscription |
| POST | `/auth/login` | Renvoie l'access token ; le refresh token est posé dans un cookie `HttpOnly`, `Secure`, `SameSite=Strict`, limité aux routes `/api/v1/auth` |
| POST | `/auth/refresh` | Lit le cookie, renvoie un nouvel access token et remplace le cookie (rotation) |
| POST | `/auth/logout` | Révoque le refresh token et efface le cookie |
| POST | `/auth/forgot-password`, `/auth/reset-password` | Réinitialisation par OTP |
| GET, PUT | `/me` | Profil |
| POST, DELETE | `/me/photo` | Photo de profil (multipart, JPEG ou PNG) |
| POST | `/me/email`, `/me/email/confirm` | Nouvelle adresse (mot de passe redemandé), appliquée après le code reçu à cette adresse |
| POST | `/me/password` | Changement de mot de passe ; ferme les autres connexions |
| POST | `/me/identity-documents` | Envoi de pièces d'identité (multipart) |
| GET, PUT | `/me/notification-preferences` | Préférences |

L'access token reste en mémoire dans l'application web (ni `localStorage`, ni cookie lisible) et se transmet dans l'en-tête `Authorization`. Le refresh token n'apparaît jamais dans le corps d'une réponse.
| DELETE | `/me` | Suppression du compte |

### 11.2 Catalogue public

| Méthode | Chemin | Description |
| --- | --- | --- |
| GET | `/public/listings` | Recherche multicritère (type, cityId, districtId, start, end, brandId, modelId, minPrice, maxPrice, fuel, gearbox, seats, chauffeur, lat, lng, radiusKm) |
| GET | `/public/listings/{id}` | Fiche annonce |
| GET | `/public/listings/{id}/availability?from&to` | Périodes indisponibles |
| POST | `/public/listings/{id}/quote` | Devis : prix détaillé pour des dates et options |
| GET | `/public/parkings`, `/public/parkings/{slug}` | Liste et page parking |
| GET | `/public/parkings/{id}/reviews` | Avis du parking |
| GET | `/public/spots/search` | Recherche de places |
| GET | `/public/referentials/{brands,models,cities,districts,equipments,categories}` | Référentiels |
| GET | `/public/home` | Annonces à la une, parkings populaires, bannières |
| GET | `/public/pages/{slug}` | Pages de contenu |

### 11.3 Espace client

| Méthode | Chemin | Description |
| --- | --- | --- |
| POST | `/me/reservations` | Créer une réservation de location (listingId, start, end, options, withChauffeur, paymentMode) |
| GET | `/me/reservations`, `/me/reservations/{id}` | Mes réservations |
| POST | `/me/reservations/{id}/cancel` | Annuler (renvoie le remboursement calculé) |
| POST | `/me/reservations/{id}/extend` | Demander une prolongation |
| POST | `/me/reservations/{id}/sign-inspection` | Signer l'état des lieux (OTP) |
| POST | `/me/payments/{id}/confirm-cash` | Confirmer ou contester un paiement espèces |
| POST | `/me/spot-bookings`, GET `/me/spot-bookings` | Places |
| POST | `/me/test-drives`, `/me/price-offers`, `/me/purchase-reservations` | Demandes d'essai, offres, réservations d'achat |
| GET | `/me/purchases` | Mes achats |
| POST | `/me/payments/initiate` | Démarrer un paiement en ligne, renvoie l'URL ou les instructions de l'agrégateur |
| GET | `/me/payments` | Historique |
| GET | `/me/receipts/{paymentId}.pdf` | Reçu PDF |
| POST, GET | `/me/reviews` | Avis |
| GET, POST, DELETE | `/me/favorites` | Favoris |
| GET, POST, DELETE | `/me/saved-searches` | Alertes |
| GET, POST | `/me/conversations`, `/me/conversations/{id}/messages` | Messagerie |
| POST | `/me/reports` | Signalement |
| POST, GET | `/me/disputes` | Litiges |
| GET | `/me/notifications`, POST `/me/notifications/read-all` | Notifications |
| POST | `/me/parking-requests` | Demande d'ouverture de parking |

### 11.4 Espace propriétaire

| Méthode | Chemin | Description |
| --- | --- | --- |
| GET, PUT | `/owner/parkings`, `/owner/parkings/{pid}` | Mes parkings, profil, horaires, politique |
| GET, POST, DELETE | `/owner/parkings/{pid}/managers` | Gestionnaires |
| CRUD | `/owner/parkings/{pid}/vehicles` | Véhicules |
| POST, PUT, DELETE | `/owner/vehicles/{vid}/photos`, `/owner/vehicles/{vid}/documents` | Photos et documents |
| CRUD | `/owner/vehicles/{vid}/maintenance` | Maintenance |
| POST | `/owner/parkings/{pid}/vehicles/import` | Import CSV |
| CRUD | `/owner/listings`, POST `/owner/listings/{id}/submit`, `/suspend`, `/archive` | Annonces |
| GET | `/owner/parkings/{pid}/reservations`, `/owner/parkings/{pid}/planning?from&to` | Réservations et planning |
| POST | `/owner/reservations/{id}/accept`, `/reject`, `/cancel`, `/no-show` | Décisions |
| POST | `/owner/reservations/{id}/check-in`, `/check-out` | États des lieux (multipart photos) |
| POST | `/owner/reservations/counter` | Réservation au guichet |
| POST | `/owner/payments/{id}/cash-received` | Confirmer un encaissement en espèces |
| GET, POST | `/owner/test-drives`, `/owner/price-offers`, `/owner/purchase-reservations` + actions `/accept`, `/reject`, `/counter`, `/conclude` | Ventes |
| POST | `/owner/vehicles/{vid}/sold-elsewhere` | Vente hors plateforme |
| CRUD | `/owner/parkings/{pid}/zones`, `/owner/zones/{zid}/spots` | Places |
| POST | `/owner/spot-bookings/scan`, `/owner/spot-bookings/{id}/entry`, `/exit` | Entrées et sorties |
| GET | `/owner/dashboard?parkingId` | Tableau de bord |
| GET | `/owner/transactions`, `/owner/transactions/export?format=csv` | Relevé |
| GET | `/owner/balance`, `/owner/settlements` | Solde et règlements |
| CRUD | `/owner/payout-accounts` | Coordonnées de reversement |
| GET, POST | `/owner/subscription`, `/owner/promotions` | Abonnement, mises en avant |
| GET | `/owner/stats` | Statistiques |
| POST | `/owner/reviews/{id}/reply` | Répondre à un avis |

### 11.5 Espace administrateur

| Méthode | Chemin | Description |
| --- | --- | --- |
| GET | `/admin/dashboard`, `/admin/inbox` | Indicateurs et éléments à traiter |
| GET, PUT | `/admin/users`, POST `/admin/users/{id}/suspend`, `/reactivate` | Utilisateurs |
| GET | `/admin/parkings`, POST `/admin/parkings/{id}/approve`, `/reject`, `/suspend`, `/verify` | Parkings |
| POST | `/admin/identity-documents/{id}/approve`, `/reject` | Pièces d'identité |
| GET | `/admin/listings`, POST `/admin/listings/{id}/approve`, `/reject` | Modération |
| GET, POST | `/admin/reports`, `/admin/reviews/{id}/hide` | Signalements et avis |
| GET | `/admin/transactions`, `/admin/transactions/export` | Transactions |
| CRUD | `/admin/commission-rates` | Taux |
| GET | `/admin/balances`, `/admin/balances/{ownerId}` | Soldes par propriétaire |
| POST, GET | `/admin/settlements` | Enregistrer et lister les règlements |
| POST | `/admin/payments/{id}/refund` | Remboursement |
| GET, POST | `/admin/disputes`, `/admin/disputes/{id}/decide` | Litiges |
| CRUD | `/admin/referentials/*`, `/admin/plans`, `/admin/pages`, `/admin/banners` | Référentiels et contenu |
| GET, PUT | `/admin/settings` | Paramètres |
| GET | `/admin/audit-logs` | Journal d'audit |
| GET | `/admin/reports/monthly?month&parkingId` | Rapports |

### 11.6 Webhooks

| Méthode | Chemin | Description |
| --- | --- | --- |
| POST | `/webhooks/payments/{provider}` | Notification de l'agrégateur : signature vérifiée, événement enregistré une seule fois (`event_id` unique), traitement idempotent |

### 11.7 Vente internationale et appels d'offres

| Méthode | Chemin | Description |
| --- | --- | --- |
| GET | `/public/listings?origin=import&country&maxDays` | Recherche des véhicules à importer |
| POST | `/public/listings/{id}/import-quote` | Prix estimé rendu Dakar détaillé |
| POST, GET | `/me/import-orders`, `/me/import-orders/{id}` | Commander et suivre une commande import |
| GET | `/me/import-orders/{id}/tracking` | Étapes d'expédition et documents |
| POST | `/me/import-orders/{id}/cancel` | Annulation avant embarquement |
| POST | `/owner/import-orders/{id}/events` | Ajouter une étape d'expédition (multipart) |
| POST | `/owner/import-orders/{id}/documents` | Ajouter un document |
| GET | `/owner/import-orders` | Commandes du vendeur |
| CRUD | `/me/organizations` | Profils organisation |
| CRUD | `/me/tenders`, POST `/me/tenders/{id}/publish`, `/close`, `/cancel` | Demandes |
| GET | `/me/tenders/{id}/bids` | Offres reçues |
| POST | `/me/tenders/{id}/accept` | Accepter une ou plusieurs offres (`[{bidId, lines:[{lineId, quantity}]}]`) |
| POST | `/me/bids/{id}/counter` | Contre-proposition |
| GET | `/owner/tenders?parkingId` | Demandes ouvertes correspondantes |
| POST, PUT, DELETE | `/owner/tenders/{id}/bid` | Envoyer, modifier, retirer son offre |
| POST | `/owner/bids/{id}/counter-response` | Répondre à une contre-proposition |
| POST | `/owner/bids/{id}/substitute` | Remplacer un véhicule devenu indisponible (RG-62) |
| GET, POST | `/admin/tenders`, `/admin/tenders/{id}/approve`, `/reject` | Modération des demandes |
| GET, POST | `/admin/organizations`, `/admin/foreign-sellers` + `/approve`, `/reject` | Validations |
| CRUD | `/admin/exchange-rates`, `/admin/customs-rules` | Taux de change et règles d'importation |
| GET, POST | `/admin/escrow`, `/admin/escrow/{milestoneId}/release`, `/block` | Libération ou blocage des fonds retenus |

## 12. Architecture technique

L'application est un monolithe modulaire Spring Boot (un module par domaine métier) servant une API REST à une application Angular. Tout tourne dans Docker, en développement comme en production. Ce choix est plus simple à construire et à déployer que des microservices, et chaque module reste découpable plus tard.

> Schéma : Application Angular → Nginx (HTTPS) → API Spring Boot → PostgreSQL 16, stockage fichiers, agrégateur de paiement (+ webhook), SMS et e-mail.

Le navigateur ne parle qu'à l'API via Nginx ; seule l'API accède à la base, aux fichiers et aux services de paiement, SMS et e-mail.

### 12.1 Choix techniques

| Couche | Choix |
| --- | --- |
| Frontend | Angular (dernière version stable), composants standalone, signals, routing en lazy loading, TypeScript strict |
| Composants UI | PrimeNG (tableaux, calendriers, formulaires, graphiques) + SCSS, design responsive mobile d'abord |
| Cartes | Leaflet + OpenStreetMap |
| Traduction | `@ngx-translate/core`, fichiers `fr.json` (et `en.json` plus tard) |
| Backend | Spring Boot (dernière version stable), Java 21 LTS minimum, Maven |
| Modules Spring | Web, Validation, Security (JWT via `oauth2-resource-server`), Data JPA, Mail, Actuator |
| Base de données | PostgreSQL 16 + extensions `btree_gist`, `pg_trgm` ; migrations Flyway |
| Mapping | MapStruct pour entité ↔ DTO ; Lombok |
| Fichiers | Stockage compatible S3 : MinIO en local, S3 ou Cloudinary en production, derrière une interface `FileStorage` |
| PDF | OpenPDF ou Thymeleaf + Flying Saucer pour reçus, bons de vente, rapports |
| SMS | Interface `SmsSender` (fournisseur local à choisir, ex. Orange SMS API) + `MockSmsSender` qui écrit dans les logs |
| E-mail | Spring Mail ; Mailpit en local |
| Paiement | Interface `PaymentGateway` : PayDunya ou CinetPay + `MockPaymentGateway` |
| Tâches planifiées | `@Scheduled` + ShedLock (expiration des réservations, relances, alertes d'expiration) |
| Documentation API | springdoc-openapi ; le client Angular est généré depuis l'OpenAPI (`openapi-generator`, cible `typescript-angular`) |
| Tests | JUnit 5, Mockito, Testcontainers (PostgreSQL réel) ; Jest ou Vitest côté Angular ; Playwright pour les parcours de bout en bout |
| Qualité | Checkstyle ou Spotless, ESLint + Prettier, couverture JaCoCo ≥ 70 % sur les services métier |
| CI | GitHub Actions : build, tests, lint, image Docker |
| Déploiement | Docker Compose sur un VPS (Nginx en reverse proxy, HTTPS Let's Encrypt) ; sauvegarde quotidienne de la base |

### 12.2 Structure du dépôt

Un seul dépôt (monorepo) avec deux applications :

```
parkimarket/
├── CLAUDE.md                 # consignes pour Claude Code
├── docker-compose.yml        # postgres, minio, mailpit, backend, frontend
├── docs/                     # ce cahier des charges, décisions d'architecture
├── backend/
│   └── src/main/java/sn/parkimarket/
│       ├── common/           # erreurs, pagination, audit, sécurité, utilitaires
│       ├── auth/             # inscription, connexion, OTP, JWT
│       ├── user/
│       ├── parking/          # parkings, horaires, gestionnaires, politiques
│       ├── vehicle/          # véhicules, photos, documents, maintenance
│       ├── listing/          # annonces, recherche, tarifs
│       ├── rental/           # réservations de location, états des lieux
│       ├── sale/             # essais, offres, réservations d'achat
│       ├── spot/             # zones, places, réservations de places
│       ├── payment/          # paiements, passerelles, webhooks, remboursements
│       ├── finance/          # commissions, reversements, règlements, soldes
│       ├── review/ messaging/ report/ dispute/ notification/
│       ├── subscription/     # plans, abonnements, mises en avant
│       └── admin/            # tableaux de bord, paramètres, référentiels, contenu
│   └── src/main/resources/db/migration/   # V1__init.sql, V2__...
└── frontend/
    └── src/app/
        ├── core/             # intercepteurs (JWT, erreurs), guards par rôle, services globaux
        ├── shared/           # composants réutilisables, pipes (FCFA, dates)
        ├── api/              # client généré depuis l'OpenAPI
        ├── public/           # accueil, recherche, fiche annonce, page parking, connexion
        ├── client/           # espace client
        ├── owner/            # espace propriétaire et gestionnaire
        └── admin/            # espace administrateur
```

Dans chaque module backend : `api/` (contrôleurs + DTO), `application/` (services, cas d'usage), `domain/` (entités, énumérations, règles), `infrastructure/` (repositories, clients externes). Un module n'accède jamais au repository d'un autre module : il passe par son service.

### 12.3 Points d'implémentation

- Les intervalles de réservation sont mappés en JPA par deux colonnes `start_at` et `end_at` ; la colonne `period` (`tstzrange`) est une colonne générée par PostgreSQL qui ajoute la marge de préparation, et porte la contrainte d'exclusion.
- La violation de la contrainte d'exclusion est traduite en erreur métier `RESERVATION_OVERLAP` (HTTP 409).
- Les calculs de prix et de commission sont dans un service pur `PricingService` sans dépendance à la base, testé unitairement sur tous les cas de la section 7.
- Les changements de statut passent par une méthode du domaine (ex. `reservation.checkIn(...)`) qui refuse les transitions non listées en section 9.6.
- Les événements métier (`ReservationConfirmed`, `CashPaymentReceived`, `SaleConcluded`...) sont publiés avec `ApplicationEventPublisher` ; les notifications, commissions et l'audit les écoutent, après commit (`@TransactionalEventListener`).
- Les variables sensibles (clés JWT, agrégateur, SMS, S3) viennent de variables d'environnement, jamais du code. Un fichier `.env.example` liste toutes les variables.

## 13. Sécurité, notifications et exigences non fonctionnelles

### 13.1 Sécurité

| ID | Exigence |
| --- | --- |
| SEC-01 | Mots de passe hachés en BCrypt (coût 12) ou Argon2. 8 caractères minimum, dont une lettre et un chiffre. |
| SEC-02 | Access token JWT signé (RS256) de 15 min, refresh token opaque de 7 jours stocké haché et rotatif, révoqué à la déconnexion et au changement de mot de passe. |
| SEC-03 | Contrôle d'accès côté serveur sur chaque endpoint (`@PreAuthorize`) et vérification d'appartenance : un propriétaire ou gestionnaire n'accède qu'aux données de ses parkings. Les guards Angular ne sont qu'un confort d'affichage. |
| SEC-04 | Limitation de débit (Bucket4j) : 5 échecs de connexion par 15 min et par couple téléphone + adresse IP ; compte bloqué pour tous au-delà de 20 échecs par heure, toutes IP confondues ; « Mot de passe oublié » reste possible pendant un blocage et le lève ; codes à usage unique : 3 envois par heure et par couple destinataire + adresse IP, 10 par heure et par destinataire toutes IP confondues (coût des SMS) ; 100 requêtes par minute et par IP. Seuils réglables dans `settings`. |
| SEC-05 | OTP de 6 chiffres, haché, valable 10 min, 5 essais maximum. Une nouvelle demande annule le code précédent et remet les essais à zéro. Seuils réglables dans `settings`. |
| SEC-06 | Fichiers : type MIME vérifié sur le contenu, taille maximum (5 Mo photo, 10 Mo document), renommage en UUID. Documents privés (identité, carte grise, NINEA) servis uniquement par URL signée de courte durée. |
| SEC-07 | Webhooks de paiement : vérification de signature, contrôle du montant et de la référence auprès de l'agrégateur, idempotence. |
| SEC-08 | HTTPS partout, en-têtes de sécurité (HSTS, CSP, X-Frame-Options), CORS limité au domaine du frontend. |
| SEC-09 | Validation de toutes les entrées (Bean Validation) ; requêtes JPA paramétrées uniquement ; protection XSS sur les textes libres (avis, messages, descriptions). |
| SEC-10 | Journal d'audit des actions sensibles (F-ADM-53) ; les logs ne contiennent ni mot de passe, ni OTP, ni numéro de pièce complet. |
| SEC-11 | Données personnelles traitées selon la loi sénégalaise n° 2008-12 sur la protection des données personnelles ; déclaration auprès de la CDP à prévoir avant la mise en ligne. |

### 13.2 Notifications

Canaux : dans l'application (toujours), SMS (événements importants), e-mail (si l'adresse existe). L'utilisateur règle ses préférences, sauf pour les messages de sécurité (OTP).

| Événement | Destinataires | Canaux |
| --- | --- | --- |
| Code OTP | Utilisateur | SMS (+ e-mail) |
| Nouvelle réservation à confirmer | Propriétaire, gestionnaires | App, SMS |
| Réservation confirmée, refusée, expirée, annulée | Client et parking | App, SMS, e-mail |
| Rappel la veille du début et 2 h avant le retour | Client | App, SMS |
| Paiement en ligne reçu, remboursement | Client et parking | App, e-mail |
| Espèces enregistrées : demande de confirmation | Client | App, SMS |
| Nouvelle commission espèces due ; relance J+7 ; blocage des espèces | Propriétaire | App, SMS, e-mail |
| Règlement enregistré | Propriétaire | App, e-mail |
| Demande d'essai, offre, contre-offre, blocage d'achat qui expire dans 12 h | Client et parking | App, SMS |
| Parking ou annonce validé, refusé, suspendu | Propriétaire | App, SMS, e-mail |
| Document de véhicule qui expire (J-30, J-7) | Propriétaire | App, e-mail |
| Nouveau message | Destinataire | App (+ SMS si non lu après 1 h) |
| Litige ouvert, décision rendue | Les deux parties | App, SMS, e-mail |
| Nouvelle annonce correspondant à une alerte | Client | App, e-mail |
| Nouvel appel d'offres correspondant ; date limite dans 24 h | Établissements concernés | App, SMS |
| Nouvelle offre reçue ; date limite atteinte | Demandeur | App, SMS, e-mail |
| Offre retenue ou non retenue ; contre-proposition ; demande modifiée | Établissement | App, SMS |
| Étape d'expédition mise à jour (commande import) | Client | App, SMS, e-mail |
| Fonds libérés à un jalon ; commande import sans mise à jour depuis 15 jours | Vendeur international ; admin | App, e-mail |

### 13.3 Exigences non fonctionnelles

| ID | Exigence |
| --- | --- |
| ENF-01 | Performance : recherche et fiche annonce en moins de 1 s (95e percentile) pour 10 000 annonces ; API en moins de 300 ms pour 95 % des appels. |
| ENF-02 | Charge : 200 utilisateurs simultanés en version 1 sans dégradation. |
| ENF-03 | Réseau : pages utilisables en 3G ; images redimensionnées (miniature 400 px, moyenne 1 000 px) et servies en WebP ; chargement progressif. |
| ENF-04 | Responsive : utilisable de 360 px (téléphone) à 1 920 px de large. Les écrans du gestionnaire (check-in, encaissement, scan) sont pensés pour le téléphone. |
| ENF-05 | Disponibilité : 99,5 % par mois ; sauvegarde quotidienne de la base, conservée 30 jours, restauration testée une fois par mois. |
| ENF-06 | Accessibilité : contrastes et navigation clavier conformes au niveau WCAG 2.1 AA sur les parcours principaux. |
| ENF-07 | SEO : pages publiques (annonces, parkings) avec rendu côté serveur (Angular SSR), titres, descriptions et URL lisibles. |
| ENF-08 | Supervision : Spring Actuator (santé, métriques), logs JSON centralisés, alerte en cas d'erreurs de paiement répétées. |
| ENF-09 | Maintenabilité : code et noms techniques en anglais, textes d'interface en français via les fichiers de traduction, aucun texte en dur dans les composants. |

## 14. Identité visuelle et expérience

L'interface suit la charte « Dakar moderne » : fond ivoire chaud, bleu océan pour la marque, terracotta pour l'action finale, ocre soleil pour les accents, et l'arche comme forme signature. Le but est une plateforme qui inspire confiance et ne ressemble pas à un site générique. La charte et les maquettes sont la référence : en cas d'écart, elles l'emportent sur les habitudes d'une bibliothèque de composants.

- Charte graphique (couleurs, polices, règles, composants) : [ParkiMarket – Charte graphique](https://claude.ai/artifact/DpUDKyhyaeXgh5uGukfGaJ)
- Maquettes des écrans clés (accueil, résultats, fiche véhicule, espace établissement, mobile) : [ParkiMarket – Maquettes](https://claude.ai/artifact/Kx4rABfcfQt8qhWgpUzasE)

### 14.1 Règles d'interface

| ID | Règle |
| --- | --- |
| UX-01 | Polices Syne (titres de 24 px et plus) et Figtree (tout le reste). Interdits : Inter, Roboto, Poppins, Montserrat. |
| UX-02 | Un seul bouton terracotta par écran, pour l'action qui fait avancer la transaction (Réserver, Acheter, Payer, Rechercher). |
| UX-03 | Couleurs, rayons, espacements et polices viennent uniquement des tokens de la charte (variables CSS) ; PrimeNG est thématisé avec ces tokens. Aucune couleur écrite en dur dans un composant. |
| UX-04 | Le prix affiché sur une carte est le prix final (frais et options choisies compris) ; le total d'une réservation ne change jamais à l'étape du paiement. |
| UX-05 | Chaque écran de paiement montre où va l'argent et quand (composants PaymentChoice et PriceSummary). |
| UX-06 | Mobile d'abord : tout parcours client se fait d'une main sur un écran de 360 px ; barre de réservation collée en bas de la fiche véhicule. |
| UX-07 | Vraies photos uniquement, jamais d'images générées par IA ni de photos de banque d'images pour les véhicules. Guide photo affiché au dépôt (trois quarts avant, intérieur, compteur, coffre, de jour). |
| UX-08 | Pas de dégradés bleu-violet, d'effets de verre, d'emoji décoratifs, de cartes à bordure colorée à gauche, ni de chiffres de façade. |
| UX-09 | Icônes Lucide (`lucide-angular`), trait 1,75 ; toujours accompagnées d'un mot pour les états. |
| UX-10 | Textes en vouvoiement, boutons qui commencent par un verbe, montants avec espaces insécables (« 165 000 FCFA »). |

### 14.2 Performance perçue

| ID | Exigence |
| --- | --- |
| UX-20 | Accueil, résultats et fiche véhicule : LCP ≤ 2,5 s, INP ≤ 200 ms, CLS ≤ 0,1 sur un téléphone moyen en 4G (mesure Lighthouse et données réelles). |
| UX-21 | Images en WebP, trois tailles (400, 1 000, 1 600 px), `srcset`, chargement différé sous la ligne de flottaison, dimensions réservées. |
| UX-22 | Squelettes de chargement aux couleurs de la charte, jamais d'écran blanc avec un indicateur qui tourne. |
| UX-23 | Budget JavaScript initial de la page d'accueil ≤ 250 Ko compressés ; polices chargées avec `font-display: swap`. |

## 15. Référencement Google et visibilité Meta

Google doit trouver chaque annonce, chaque établissement et chaque page « location voiture + ville » ; Meta (Facebook, Instagram, WhatsApp) doit pouvoir montrer les véhicules en publicité et mesurer les réservations. Le socle technique (SSR, URL, données structurées, mesure) se construit dès les lots 2 et 3, pas à la fin.

Deux limites à connaître : les résultats enrichis « vehicle listing » de Google [ne sont disponibles qu'en anglais aux États-Unis](https://developers.google.cn/search/docs/appearance/structured-data/vehicle-listing?hl=en), et les annonces Google Vehicle Ads [ne couvrent que quelques pays](https://support.google.com/google-ads/answer/11189169?hl=en), pas le Sénégal. Le référencement passe donc par le SEO classique, les données structurées générales et la publicité Search et Performance Max.

### 15.1 SEO technique

| ID | Exigence | Lot |
| --- | --- | --- |
| SEO-01 | Rendu côté serveur (Angular SSR) pour toutes les pages publiques ; pages ville et catégorie pré-rendues et rafraîchies chaque heure. | 2 |
| SEO-02 | URL lisibles en français : `/location-voiture/dakar`, `/location-voiture/dakar/almadies`, `/location-4x4/saint-louis`, `/voiture-a-vendre/dakar`, `/vehicule/toyota-land-cruiser-prado-2021-dakar-a1b2c3`, `/etablissement/parking-liberte-6`. Redirection 301 si le titre change. | 2 |
| SEO-03 | Balises `title` et `meta description` uniques par page, à partir de modèles (ex. « Toyota Land Cruiser Prado 2021 à louer à Dakar dès 45 000 FCFA/jour – ParkiMarket »). Modèles modifiables par l'admin. | 2 |
| SEO-04 | `canonical` sur chaque page ; filtres et tris en `noindex, follow` sauf les combinaisons ville × catégorie choisies ; pagination indexable. | 2 |
| SEO-05 | `sitemap.xml` généré automatiquement (index + annonces + établissements + pages ville et catégorie), avec `lastmod` ; `robots.txt` qui bloque `/me`, `/owner`, `/admin`, `/api`. | 2 |
| SEO-06 | Annonce retirée : page conservée 90 jours avec « Plus disponible » et des véhicules proches, puis 410 ; véhicule vendu : idem avec « Vendu ». | 4 |
| SEO-07 | Texte alternatif automatique des photos : « Toyota Land Cruiser Prado 2021 à louer à Dakar – vue avant ». | 2 |
| SEO-08 | Fil d'Ariane visible sur les pages publiques (Accueil › Location › Dakar › Almadies). | 2 |
| SEO-09 | Langue `fr-SN` déclarée ; structure prête pour l'anglais (`hreflang`) plus tard. | 2 |

### 15.2 Données structurées (JSON-LD)

| Page | Types schema.org |
| --- | --- |
| Toutes | `Organization` (logo, réseaux sociaux, contact), `WebSite`, `BreadcrumbList` |
| Fiche véhicule à vendre | `Car` avec `Offer` (prix en XOF, disponibilité, état neuf ou occasion, vendeur), `vehicleIdentificationNumber` si public, `mileageFromOdometer`, `AggregateRating` de l'établissement |
| Fiche véhicule à louer | `Car` + `Offer` avec `priceSpecification` par jour, `areaServed` |
| Page établissement | `AutoRental`, `AutoDealer` ou `ParkingFacility` selon le type, avec adresse, coordonnées GPS, horaires, téléphone, `AggregateRating` et avis |
| Pages d'aide et guides | `FAQPage` lorsque la page est une vraie FAQ, `Article` pour les guides |

Chaque bloc est validé dans l'outil de test des résultats enrichis de Google avant la mise en ligne, puis suivi dans Search Console.

### 15.3 Contenu et pages d'atterrissage

| ID | Exigence | Lot |
| --- | --- | --- |
| SEO-20 | Pages ville × catégorie (« Location voiture Dakar », « Location 4x4 Saint-Louis », « Voitures à vendre Thiès », « Voitures importées de Belgique ») avec inventaire réel, un texte d'introduction unique et une FAQ. Une page n'est indexée que si elle compte au moins 3 annonces actives (seuil réglable). | 6 |
| SEO-21 | Guides pratiques rédigés par l'équipe (ex. « Louer une voiture à l'aéroport AIBD », « Importer une voiture au Sénégal : étapes et coûts », « Louer des véhicules pour un événement »), éditables dans les pages de contenu (F-ADM-51). | 6 |
| SEO-22 | Bloc de liens internes en bas de page vers les villes et catégories voisines (voir maquette Accueil). | 2 |
| SEO-23 | Chaque établissement est encouragé à créer sa fiche Google Business Profile avec un lien vers sa page ParkiMarket (aide dans son espace). | 4 |

### 15.4 Mesure et publicité Google

| ID | Exigence | Lot |
| --- | --- | --- |
| MKT-01 | Google Tag Manager et Google Analytics 4, avec les identifiants saisis par l'admin (pas dans le code). | 3 |
| MKT-02 | Événements de conversion : `search`, `view_item`, `add_to_wishlist`, `begin_checkout`, `purchase` (réservation confirmée, avec montant), `generate_lead` (demande d'essai, offre d'achat, appel d'offres publié), `sign_up` (client et établissement). | 3 |
| MKT-03 | Google Search Console et Bing Webmaster Tools reliés ; sitemap soumis. | 2 |
| MKT-04 | Conversions Google Ads importées depuis GA4, conversions améliorées activées (e-mail ou téléphone haché). | 6 |
| MKT-05 | Paramètres UTM conservés jusqu'à la réservation et enregistrés sur la transaction (source, campagne), pour mesurer le coût par réservation. | 3 |

### 15.5 Meta : Facebook, Instagram, WhatsApp

| ID | Exigence | Lot |
| --- | --- | --- |
| MKT-10 | Meta Pixel dans le navigateur et API Conversions côté serveur (Spring) pour les mêmes événements. Chaque événement porte un `event_id` identique des deux côtés pour que Meta [élimine les doublons](https://developers.facebook.com/docs/marketing-api/conversions-api/deduplicate-pixel-and-server-events), plus `external_id` haché. | 3 |
| MKT-11 | Correspondance des événements : `Search`, `ViewContent` (fiche), `AddToWishlist`, `InitiateCheckout`, `Purchase` (réservation confirmée, valeur en XOF), `Lead` (essai, offre, appel d'offres), `CompleteRegistration`. | 3 |
| MKT-12 | Flux catalogue des véhicules publié à une URL (`/feeds/meta-vehicles.xml`, mis à jour chaque heure) : identifiant, titre, description, prix, disponibilité, état, lien, photos, marque, modèle, année, kilométrage, carburant, boîte, ville. Meta accepte un [catalogue automobile](https://developers.facebook.com/docs/marketing-api/auto-ads/guides/catalog) en CSV, TSV ou XML ; si les annonces automobiles ne sont pas ouvertes au Sénégal, le même flux sert de catalogue produit classique. | 4 |
| MKT-13 | Balises Open Graph sur chaque page publique, avec une image de partage générée par annonce (photo, prix, nom de la plateforme). | 2 |
| MKT-14 | Boutons « Partager sur WhatsApp » et « Contacter sur WhatsApp » sur la fiche véhicule ; le contact passe par un lien `wa.me` vers le numéro professionnel de l'établissement, avec un message prérempli contenant la référence de l'annonce. | 4 |
| MKT-15 | Liens UTM prêts à copier pour les publications Facebook, Instagram et les statuts WhatsApp des établissements (dans leur espace). | 6 |

### 15.6 Consentement et données

- Bandeau de consentement au premier accès : mesure d'audience et publicité acceptées ou refusées séparément. Sans accord, ni Pixel, ni balises publicitaires ; GA4 en mode consentement refusé (Google Consent Mode).
- Données envoyées à Google et Meta : identifiants hachés (SHA-256) seulement, jamais de pièce d'identité, de plaque d'immatriculation ni de message.
- Aucun détail des appels d'offres d'organisations politiques n'est envoyé aux plateformes publicitaires : seul un événement `Lead` sans contenu.
- Les identifiants (GTM, GA4, Pixel, jeton de l'API Conversions) sont saisis par l'admin et activables par drapeau de fonctionnalité (`tracking.google`, `tracking.meta`).

## 16. Plan de réalisation avec Claude Code

Le projet se construit en 9 lots, chacun livrable et testé avant de passer au suivant. Le MVP qu'on peut mettre en ligne correspond aux lots 0 à 3 : location de véhicules avec paiement en ligne ou en espèces, commissions et règlements.

### 16.1 Lots

| Lot | Contenu | Fonctionnalités | Terminé quand |
| --- | --- | --- | --- |
| 0 – Socle | Monorepo, Docker Compose (PostgreSQL, MinIO, Mailpit), projets Spring Boot et Angular, charte graphique appliquée (tokens, polices, thème PrimeNG), Flyway, gestion des erreurs, OpenAPI, CI, `CLAUDE.md` | — | `docker compose up` lance tout ; un endpoint `/health` et une page d'accueil vide répondent ; la CI passe |
| 1 – Comptes | Inscription, OTP (mock SMS), connexion JWT, refresh, profil, rôles, guards Angular | F-CLI-01 à 04 | Un utilisateur s'inscrit, se connecte, modifie son profil ; tests de sécurité SEC-01 à 05 |
| 2 – Catalogue | Parkings (demande, validation admin), véhicules, photos, documents, annonces location et vente, modération, référentiels, recherche publique, fiches | F-CLI-10 à 15 ; F-PRO-01 à 03, 10 à 12, 14, 20, 21, 24 ; F-ADM-02, 10, 11, 13, 20, 23 | Un parking validé publie un véhicule, visible et trouvable par un visiteur |
| 3 – Location et argent | Réservation, calendrier, devis, paiement en ligne (mock puis agrégateur réel), espèces, commissions, soldes, règlements, remboursements, notifications de base, tableaux de bord | F-CLI-05, 20 à 26, 50, 55 ; F-PRO-05, 06, 15, 30, 31, 34, 60 à 63 ; F-ADM-01, 12, 30 à 34, 36, 50, 53 | Les 3 cas de l'exemple 8.3 donnent exactement les soldes attendus ; aucune double réservation possible sous charge concurrente |
| 4 – Vente et social | Essais, offres, réservations d'achat, conclusion de vente, avis, messagerie, favoris, carte, signalements, gestionnaires | F-CLI-13, 16, 30 à 35, 51 à 53 ; F-PRO-04, 22, 40 à 43 ; F-ADM-21, 22 | Une vente complète avec acompte, et une autre en espèces, aboutissent avec la bonne commission |
| 5 – Opérations | État des lieux check-in/check-out, caution, frais supplémentaires, places de parking, QR code, réservation au guichet, litiges, alertes d'expiration, relances et blocage des espèces | F-CLI-28, 40 à 43, 54 ; F-PRO-13, 32, 33, 35, 36, 50 à 53 ; F-ADM-35, 40, 41 | Une location va de la réservation au check-out avec retenue sur caution ; un litige est tranché |
| 6 – Monétisation et finitions | Abonnements, mises en avant, tarifs saisonniers, import CSV, statistiques, rapports, alertes de recherche, comparateur, prolongation, pages de contenu, bannières, SSR et SEO, suppression de compte | Tout le reste | Toutes les fonctionnalités listées sont couvertes ; parcours Playwright verts |
| 7 – Appels d'offres | Demandes de location en volume et d'achat, profils organisation, offres scellées, comparateur, acceptation de plusieurs offres, réservations groupées, modération | F-AO-01 à 32 ; RG-60 à 66 | Une demande de 30 véhicules est couverte par deux établissements et donne deux réservations groupées avec la bonne commission |
| 8 – Vente internationale | Comptes vendeurs internationaux, annonces à importer, devises et taux, estimation des droits, commandes, séquestre par jalons, suivi d'expédition, remise en parking partenaire | F-INT-01 à 27 ; RG-50 à 54 | Une commande va de l'acompte à la remise des clés, avec libération des fonds à chaque jalon |

### 16.2 Consignes à mettre dans `CLAUDE.md`

- Ce cahier des charges est la référence : il est copié dans `docs/cahier-des-charges.md`. Toujours citer les identifiants (F-xxx, RG-xx, SEC-xx) dans les commits et les tests.
- Travailler un lot à la fois, et dans un lot, une fonctionnalité à la fois : migration Flyway → entités → service + tests → contrôleur + tests d'intégration → régénération du client OpenAPI → écrans Angular.
- Ne jamais modifier une migration déjà appliquée : créer une nouvelle migration.
- Tests obligatoires avant de considérer une tâche terminée : `./mvnw verify` et `npm test` doivent passer.
- Code, noms de classes et de colonnes en anglais ; textes affichés en français via `fr.json`.
- Montants en `long` (FCFA), jamais en `double`. Dates en `Instant` côté Java.
- Aucune clé ni mot de passe dans le code ; tout passe par `.env`.
- Les services externes (paiement, SMS, stockage) ont toujours une implémentation mock activée par le profil `dev`.
- En cas de doute sur une règle, ne pas inventer : ajouter la question dans `docs/questions-ouvertes.md` et continuer avec la valeur par défaut de ce document.

### 16.3 Exemple de demande à Claude Code pour un lot

```
Lis docs/cahier-des-charges.md et CLAUDE.md.
Implémente le lot 3, en commençant par F-CLI-20 à F-CLI-24 (réservation de location)
et les règles RG-10 à RG-13. Propose d'abord ton plan (migrations, classes, endpoints,
écrans), puis implémente-le étape par étape avec les tests. Arrête-toi à la fin de
chaque fonctionnalité pour que je vérifie.
```

### 16.4 Critères d'acceptation des parcours clés

```gherkin
Scénario: Location payée en espèces
  Étant donné un parking validé qui accepte les espèces, commission location 10 %
  Et une annonce de location à 25 000 FCFA par jour
  Quand un client réserve 3 jours en choisissant "Espèces au parking"
  Alors la réservation est CONFIRMEE (confirmation automatique)
  Et un paiement EN_ATTENTE_ESPECES de 75 000 FCFA existe
  Quand le gestionnaire confirme "Espèces reçues" pour 75 000 FCFA
  Alors le paiement est ENCAISSE
  Et une commission DUE_PAR_PROPRIETAIRE de 7 500 FCFA est créée
  Et le solde du propriétaire indique "vous devez 7 500 FCFA"

Scénario: Double réservation impossible
  Étant donné un véhicule réservé du 10 au 12 décembre
  Quand deux clients réservent en même temps du 11 au 13 décembre
  Alors une seule réservation au plus est créée
  Et l'autre reçoit l'erreur RESERVATION_OVERLAP (HTTP 409)

Scénario: Règlement avec compensation
  Étant donné un propriétaire à qui la plateforme doit 67 500 FCFA (paiements en ligne)
  Et qui doit 22 500 FCFA de commissions espèces
  Quand l'admin enregistre un règlement COMPENSE
  Alors le montant net versé au propriétaire est 45 000 FCFA
  Et toutes les commissions et reversements concernés passent à REGLEE / REVERSE

Scénario: Paiement en ligne non finalisé
  Étant donné une réservation EN_ATTENTE_PAIEMENT créée il y a 16 minutes
  Quand la tâche planifiée d'expiration s'exécute
  Alors la réservation est EXPIREE et les dates sont de nouveau disponibles
```

```gherkin
Scénario: Appel d'offres de location couvert par deux établissements
  Étant donné une organisation validée qui publie une demande confidentielle
  Et la demande porte sur 30 véhicules 4x4 avec chauffeur, du 1er au 21 février, offres partielles acceptées
  Quand l'établissement A propose 20 véhicules et l'établissement B en propose 15
  Alors A ne voit pas l'offre de B, et le nom du demandeur reste caché
  Quand le demandeur accepte 20 véhicules chez A et 10 chez B
  Alors deux réservations groupées sont créées, avec 20 et 10 réservations bloquées dans les calendriers
  Et la demande passe à ATTRIBUEE et les autres offres à NON_RETENUE

Scénario: Commande d'un véhicule à importer
  Étant donné une annonce à importer à 10 000 EUR, transport 1 200 EUR, acompte 30 %
  Quand un client commande et paie l'acompte en ligne
  Alors le prix est converti à 655,957 FCFA par euro et figé sur la commande
  Et l'acompte reste retenu par la plateforme
  Quand le vendeur enregistre l'embarquement avec un numéro de connaissement
  Alors le jalon EMBARQUEMENT est libéré vers le vendeur, moins la commission
```

### 16.5 Questions ouvertes à trancher

- [ ] Nom définitif et nom de domaine.
- [ ] Agrégateur de paiement : PayDunya ou CinetPay (frais, délais d'ouverture du compte marchand).
- [ ] Fournisseur SMS.
- [ ] Taux de commission définitifs et prix des abonnements.
- [ ] Faut-il imposer un acompte en ligne minimum pour les espèces dès le lancement ?
- [ ] Hébergement : VPS au Sénégal ou chez un fournisseur international.
- [ ] Conditions générales et déclaration CDP à faire rédiger ou vérifier par un juriste.

* [ ] Séquestre (argent retenu pour les ventes import) : vérifier avec un juriste et l'agrégateur de paiement si la plateforme peut conserver ces fonds, ou s'il faut passer par un partenaire agréé.
* [ ] Barèmes de douane et âge maximum des véhicules importés : à obtenir auprès de la douane sénégalaise ou d'un transitaire avant le lot 8.
* [ ] Transitaires partenaires : en choisir un ou deux pour proposer le dédouanement intégré.
* [ ] Campagnes électorales : faire vérifier par un juriste les règles du Code électoral sur les dépenses de campagne, pour savoir quels documents demander aux candidats.
