# Questions ouvertes

À trancher par le porteur du projet. Claude Code ajoute ici toute question qu'il rencontre, avec la
valeur par défaut qu'il a appliquée en attendant.

| Question | Valeur appliquée en attendant | Réponse |
| --- | --- | --- |
| Nom définitif et nom de domaine | ParkiMarket | |
| Agrégateur de paiement : PayDunya ou CinetPay | `MockPaymentGateway` | |
| Fournisseur SMS | `MockSmsSender` | |
| Taux de commission de départ (fixés ensuite par l'admin) | Exemples de la section 8.2 | |
| Prix des abonnements (module désactivé au lancement) | Aucun plan créé | |
| Acompte sécurisé minimum pour les paiements directs au lancement | 0 % | |
| Hébergement : VPS au Sénégal ou fournisseur international | — | |
| Séquestre : la plateforme peut-elle garder les fonds, ou faut-il un partenaire agréé ? (juriste + agrégateur) | Fonds bloqués gérés par la plateforme | |
| Barèmes de douane et âge maximum des véhicules importés | Règles vides, saisies par l'admin | |
| Transitaires partenaires | — | |
| Code électoral : documents à demander aux candidats pour les appels d'offres | Profil organisation standard | |
| CGU, CGV, déclaration CDP | À rédiger par un juriste | |
| Version d'Angular et de PrimeNG (PrimeNG 22 n'est plus sous licence MIT et exige une clé) | Angular 21 et PrimeNG 21 (MIT) | Validé au lot 0 (05/12/2026). Pas de passage à Angular 22 ou PrimeNG 22 sans accord |
| Version de Node | Compatibilité Node 20.19 en local (`engines`) ; Node 24 dans les images Docker et la CI. À noter : Node 20 n'est plus maintenu | Validé au lot 0 (05/12/2026) |
| Icônes : `lucide-angular` (cité en UX-09 et dans la charte) est déprécié | Remplacé par `@lucide/angular` | Validé au lot 0 (05/12/2026) |
| La maquette Main montre « À importer » et « Appels d'offres », modules désactivés avant les lots 8 et 7 | Maquette reproduite, mais liens des modules désactivés masqués (en-tête et pied de page, 9.7) | Validé au lot 0 (05/12/2026) |
| Documentation de l'API (`/swagger-ui`, `/v3/api-docs`) : la fermer en production ? | Fermée par défaut, ouverte par le seul profil `dev` (y compris le profil Docker `app`, qui sert aux essais locaux) | Validé (05/12/2026) : fermée en production |
| Alertes `npm audit` sur des outils de développement (`openapi-generator-cli` 2.35.0, dernière version compatible Node 20.19, et Angular CLI) ; aucune sur les dépendances de production | Acceptées ; `shell-quote` forcé en version corrigée | |
| Conservation des jetons dans le navigateur (11.1) | Refresh token en cookie `HttpOnly`, `Secure`, `SameSite=Strict` ; access token en mémoire. Section 11.1 adaptée | Validé (05/12/2026) |
| Premier administrateur | `SUPER_ADMIN` créé au démarrage depuis `.env` s'il n'en existe aucun ; changement de mot de passe obligatoire à la première connexion ; mot de passe jamais journalisé (étapes 1.2 et 1.5) | Validé (05/12/2026) |
| Numéros acceptés (F-CLI-01 dit « format +221 ») | Numéros internationaux E.164 (libphonenumber), Sénégal par défaut dans le formulaire. SMS seulement vers les pays de `sms.allowed_countries` (au départ `SN`) ; ailleurs, code par e-mail et adresse obligatoire | Validé (05/12/2026) ; F-CLI-01 mise à jour |
| Canal du code à usage unique (13.2 : « SMS (+ e-mail) ») | Un seul canal tant que l'adresse n'est pas vérifiée, sinon la copie permettrait de valider le numéro d'un tiers. Copie par e-mail uniquement vers une adresse déjà confirmée. Le faux service SMS (`dev`, `test`) écrit le code dans les logs | Validé (05/12/2026) |
| Profil : e-mail et téléphone | Téléphone non modifiable au lot 1. Tout changement d'e-mail est confirmé par un code envoyé à la nouvelle adresse avant d'être appliqué (étape 1.4) | Validé (05/12/2026) |
| Fonctionnalité future : changement de téléphone, avec code sur le nouveau numéro | Non planifiée | À placer dans un lot |
| Seuils et durées de sécurité ; photo de profil | Seuils dans `settings` (écran au lot 3, F-ADM-50) ; photo JPEG ou PNG, 5 Mo au plus, réencodée sans métadonnées | Validé (05/12/2026) |
| Inscription jamais validée | Gardée à part (`pending_registrations`) 24 h (`settings`) ; aucun compte avant la saisie du code. Plusieurs demandes sur un même numéro coexistent, pour qu'un tiers ne puisse pas annuler celle d'autrui ; la première validée l'emporte | |
| Fournisseur SMS absent en production | L'application ne démarre pas sans fournisseur : seul le faux service existe (`app.sms.provider=mock`) | |
| L'inscription ne doit pas révéler qu'un compte existe | Réponse identique ; le titulaire reçoit « Vous avez déjà un compte ParkiMarket… » à la place du code. Une adresse n'est unique que parmi les adresses prouvées : une adresse seulement déclarée ne bloque personne | Validé (05/12/2026) |
| Limite restante : numéro hors pays SMS déjà pris | Le code partirait à l'adresse saisie par le demandeur, qui reçoit alors le message « Vous avez déjà un compte » et apprend que le numéro est pris. Inévitable tant que ce numéro, non prouvé, reste unique (RG-03) ; la limite par IP (SEC-04, étape 1.6) freinera les essais | Validé (06/12/2026) |
| Connexion par adresse e-mail (F-CLI-02) | Seulement avec une adresse prouvée par un code. Les comptes inscrits par SMS pourront prouver la leur dans le profil (étape 1.4) | Validé (06/12/2026) |
| Comptage des tentatives de connexion (SEC-04) | Seuls les échecs comptent ; un succès efface ceux du couple téléphone + IP, pas le total du compte. Un seuil modifié s'applique aussitôt et remet le compteur à zéro. Compteurs en mémoire (une seule instance d'API) | |
| Blocage volontaire d'un compte (SEC-04) | Décidé le 06/12/2026 : 5 échecs par 15 min et par couple téléphone + IP ; compte bloqué pour tous au-delà de 20 échecs par heure (`security.login.account_*`). Un tiers disposant de 4 adresses IP peut encore bloquer un compte une heure ; « Mot de passe oublié » lève le blocage | 06/12/2026 |
| Jeton d'accès après déconnexion ou changement de mot de passe | Reste valable jusqu'à son expiration (15 min au plus) ; seul le renouvellement est révoqué immédiatement (SEC-02). Une suspension devra couper l'accès immédiatement (F-ADM-10, lot 2) | Validé (06/12/2026) |
| Avertissement de taille du premier chargement Angular | Seuil relevé de 500 à 550 ko (507 ko bruts, 120 ko compressés) ; erreur toujours à 1 Mo | Validé (06/12/2026) |
| Adresse IP du visiteur (SEC-04) | Lue dans `X-Forwarded-For` seulement si l'appel vient d'un réseau privé (Nginx, proxy de développement). Un hébergement avec un relais public devant Nginx demandera de le déclarer | |
| Mot de passe oublié sans compte (F-CLI-03) | Même réponse, mêmes limites et mêmes essais ; un code est créé mais jamais envoyé. L'envoi se fait après la réponse | |
| Épuisement des codes par un tiers (F-CLI-03, SEC-04, SEC-05) | Décidé le 06/12/2026 : 3 codes par heure et par destinataire + adresse IP, 10 par destinataire toutes IP confondues (`security.otp.max_sends_*`). Un tiers disposant de 4 adresses IP peut encore épuiser les 10 codes d'une heure | 06/12/2026 |
| Envoi du code de réinitialisation | SMS si le numéro est prouvé et d'un pays couvert, copie à l'adresse prouvée ; sinon e-mail prouvé seul ; sinon rien. Aucun envoi à un compte suspendu | |
| Nouveau code : ce qu'il annule (SEC-05) | Le code précédent de la même demande (même identifiant saisi, même inscription), avec essais remis à zéro, soit au plus 50 essais par heure et par destinataire. Les codes demandés par téléphone et par e-mail ne s'annulent pas entre eux, ce qui révélerait qu'ils sont liés ; une réinitialisation réussie les annule tous. Une nouvelle inscription n'annule pas celle d'un autre | |
| Changement d'e-mail : protection (F-CLI-04) | Mot de passe redemandé (compté comme un essai de connexion) : l'adresse prouvée permet de se connecter et de réinitialiser le mot de passe. Même réponse si l'adresse appartient à un autre compte | |
| Alerte lors d'un changement d'e-mail ou de mot de passe (F-CLI-04, SEC-10) | Décidé le 06/12/2026 : message à l'ancienne adresse prouvée, sinon SMS ; jamais à une adresse non prouvée. Envoyé après validation, un échec d'envoi n'annule rien. Aussi après une réinitialisation « mot de passe oublié » | Validé (06/12/2026) |
| Langues proposées (F-CLI-04) | Français seulement (`profile.locales`), seule langue traduite | Validé (06/12/2026) |
| Date de naissance | Facultative, aucun âge minimum imposé par le profil (le contrôle viendra avec la location, F-CLI-05) | |
| Photo de profil (SEC-06) | Publique sous un nom tiré au sort ; réencodée sans métadonnées, orientation appliquée, réduite à 800 px (`files.avatar.max_side`) | Validé (06/12/2026) |
| Stockage de fichiers en production | Seul le stockage sur disque existe (`app.storage.provider=local`) ; l'implémentation S3 reste à écrire avant la mise en ligne | |
| Photos de profil et pièces d'identité (lot 3, F-CLI-05) | À faire au lot 3 : quand les liens signés existeront pour les pièces d'identité, les photos de profil devront les utiliser aussi, visibles seulement par l'admin et les établissements où le client a une réservation | Décidé (06/12/2026) |
| Modules (9.7, F-ADM-53) | Choix par défaut : un module désactivé répond 404 `FEATURE_DISABLED` ; les deux modes de paiement ne peuvent pas être coupés ensemble (409 `PAYMENT_MODE_REQUIRED`, lignes verrouillées pour les modifications simultanées) ; cache vidé après validation ; rôles ADMIN et SUPER_ADMIN ; seules les modifications réelles sont journalisées | Validé (14/12/2026) |
| Limite de requêtes (SEC-04) | Choix par défaut : 100 requêtes par minute et par IP sur `/api`, seuil `security.requests.max_per_minute` ; réponse 429 `RATE_LIMITED` avec `Retry-After` ; `/actuator/health` exclu ; l'IP du visiteur vient de `X-Forwarded-For`, transmis aussi par le rendu serveur. Une page rendue côté serveur compte pour une requête par appel d'API qu'elle fait | Validé (14/12/2026) pour le développement. Seuil à relever en production (adresses IP partagées par les opérateurs mobiles et les campus). À terme, limite par utilisateur pour les requêtes connectées, par IP pour les visiteurs |
| Parcours Playwright | Choix par défaut : base dédiée `parkimarket_e2e` recréée à chaque lancement ; code d'inscription lu dans Mailpit (numéro français, e-mail) ; job CI `e2e` avant la construction des images | Validé (14/12/2026) |
| Lot 2 : dates dans la recherche | Masquées jusqu'au lot 3 (pas de filtre sans effet) | Validé (14/12/2026) |
| Lot 2 : fiche annonce (F-CLI-14) | Prix et conditions seulement : ni réservation, ni contact, ni avis, ni calendrier, ni numéro de téléphone (contournement) | Validé (14/12/2026) |
| Lot 2 : carte, distance, note (F-CLI-12, F-CLI-13) | Carte, tri par distance et « autour de moi » au lot 4 ; tri par note masqué sans avis | Validé (14/12/2026) |
| Lot 2 : places et vendeurs internationaux | Masqués : places au lot 5, inscription des vendeurs au lot 8 | Validé (14/12/2026) |
| Documents privés (F-PRO-01, F-PRO-12) | Visibles par l'admin et par le propriétaire pour les siens, chaque consultation journalisée ; JPEG, PNG ou PDF, 10 Mo ; JPEG et PNG réencodés sans métadonnées (position GPS) | Validé (14/12/2026) |
| Annonce : « demander une correction » (F-ADM-20, 9.6) | Retour en `BROUILLON` avec le motif ; `REFUSEE` repasse en `BROUILLON` à la modification | Validé (14/12/2026) |
| Modification d'une annonce publiée, établissement non vérifié (F-PRO-24) | Titre, description, photos : modération, l'ancienne version reste visible jusqu'à la décision de l'admin ; prix : immédiat. Signaler avant de l'implémenter si le travail est trop lourd | Validé (14/12/2026) |
| Immatriculation (RG-03, RG-05) | Normalisée (majuscules, sans espaces ni tirets) avant contrôle ; unique parmi les véhicules ni supprimés ni vendus (index unique partiel) : un véhicule vendu peut être enregistré par un autre établissement | Validé (14/12/2026) |
| Notifications de validation, refus, suspension | SMS et e-mail maintenant ; centre de notifications dans l'application plus tard | Validé (14/12/2026) |
| Liens du pied de page sans page | Masqués jusqu'à leur lot | Validé (14/12/2026) |
| Rôles et suspension (F-ADM-10) | Statut et rôles lus en base à chaque requête connectée, sans cache ; un compte suspendu masque les annonces de tous ses établissements | Validé (14/12/2026) |
| Images (UX-21) | Remplacé par la décision Cloudinary ci-dessous : tailles 400, 1 000 et 1 600 px et format automatique d'après l'URL, pas de bibliothèque WebP native | Validé (14/12/2026) |
| Test de performance (ENF-01) | 10 000 annonces, catégorie de tests à part : lancée en CI, pas par `./mvnw verify` | Validé (14/12/2026) |
| Image Open Graph (MKT-13) | Polices Syne et Figtree incluses dans l'image Docker | Validé (14/12/2026) |
| Référentiels (F-ADM-23) | Choix par défaut : adresse (slug) fixée à la création et conservée au renommage ; suppression logique refusée tant que des éléments en dépendent ; motifs de litige au lot 5 avec les litiges ; listes initiales de villes, quartiers, marques et modèles à relire | Validé (15/12/2026) |
| Suspension d'un compte (F-ADM-10) | Motif obligatoire, conservé dans le journal et non envoyé ; la personne est prévenue par e-mail prouvé, sinon par SMS, à la suspension et à la réactivation | Validé (14/12/2026) |
| Qui agit sur quel compte (F-ADM-10) | Personne sur son propre compte ; seul un super-administrateur agit sur un administrateur | Validé (14/12/2026) |
| Réinitialisation par l'admin (F-ADM-10) | Envoi d'un code au titulaire (saisi avec le numéro sur « Mot de passe oublié », « J'ai déjà un code ») ; l'admin ne voit ni ne choisit de mot de passe ; les connexions ne tombent qu'au changement. Les limites d'envoi de codes s'appliquent | Validé (15/12/2026) |
| Historique d'un compte (F-ADM-10) | Actions d'administration sur le compte ; réservations, paiements et établissements s'ajouteront avec leurs lots | Validé (15/12/2026) |
| Stockage des images et documents (F-CLI-04, F-PRO-01, F-PRO-12, SEC-06) | Cloudinary en production, par dossiers : `parkimarket/avatars/`, `etablissements/{parkingId}/`, `vehicules/{vehicleId}/`, `documents/etablissements/{parkingId}/`, `documents/vehicules/{vehicleId}/` (tous sous `parkimarket/`) | Validé (14/12/2026) |
| Images publiques et documents privés | Images en mode `upload` ; documents en mode `authenticated`, jamais d'URL Cloudinary dans le navigateur : l'API contrôle les droits, récupère le fichier par lien signé, le transmet et journalise. La base garde le `public_id`, un service construit les URL | Validé (14/12/2026) |
| Fichiers en développement et en test | Disque, même arborescence, redimensionnement JPEG en Java standard ; les tests n'appellent jamais Cloudinary. Clé `CLOUDINARY_URL` dans `.env` et `.env.example` | Validé (14/12/2026) |
| Contact de l'assistance dans le message de suspension (F-ADM-10) | Paramètres `support.email` et `support.phone`, vides au départ (message sans coordonnées) ; adresse et numéro à fournir | À compléter |
| Catégorie d'un véhicule (F-ADM-23, F-PRO-10) | Celle du modèle n'est qu'une valeur par défaut : le formulaire véhicule (2.6) la préremplit, l'établissement peut la changer (`vehicles.category`) | Validé (14/12/2026) |
| Modèle absent de la liste | À prévoir : l'établissement saisit le nom du modèle (2.6), l'admin l'ajoute au référentiel depuis « À traiter » (2.4) | Validé (14/12/2026) |
| Photo de profil (F-CLI-04) | Privée (`authenticated`) : adresses signées, en trois tailles, remises par l'API à la personne et à l'admin. Une adresse signée Cloudinary n'expire pas : elle reste valable jusqu'au remplacement de la photo | Validé (14/12/2026) |
| Pièces obligatoires et moment du dépôt (F-PRO-01) | Seule la CNI du gérant est obligatoire ; numéros et pièces NINEA et RCCM sont facultatifs. Les pièces se déposent après la demande ; sans CNI, le dossier est « incomplet » | Validé (14/12/2026) |
| Coordonnées GPS (F-PRO-01) | Facultatives : bouton « Utiliser ma position » ; la carte vient au lot 4 | Validé (14/12/2026) |
| Modification du dossier | En attente ou après refus, toutes les pièces ; après validation, NINEA, RCCM et CNI du gérant se remplacent (la CNI ne se retire pas). CNI remplacée : établissement en ligne, badge conservé, à contrôler dans « À traiter ». Une pièce remplacée est conservée (RG-05) | Validé (14/12/2026) |
| Limites des dossiers (SEC-04, SEC-06) | Paramètres : 5 demandes en attente par compte, 10 photos, 20 documents déposés par établissement ; lien signé des documents valable 60 s | Validé (14/12/2026) |
| PDF déposés (SEC-06) | Reconnus à leur contenu et conservés tels quels : leurs métadonnées ne sont pas retirées | Validé (14/12/2026) |
| Validation d'un dossier incomplet (F-ADM-11) | Impossible tant que la CNI du gérant manque ; un dossier sans NINEA ni RCCM est validable (remplace la règle de la 2.3) | Validé (14/12/2026) |
| GPS des établissements validés (F-PRO-01, F-CLI-13) | À demander au lot 4 (carte) à ceux qui ne l'ont pas renseigné | Validé (14/12/2026) |
| Badge « vérifié » (F-ADM-11) | Attribué par une action séparée aux établissements validés ; retrait possible avec un motif journalisé | Validé (14/12/2026) |
| Critères d'attribution du badge « vérifié » (F-ADM-11) | NINEA et RCCM fournis (numéros et pièces) puis contrôlés par l'administrateur ; l'API refuse le badge sinon | Validé (14/12/2026) |
| Rôle propriétaire et motifs (F-ADM-11, F-ADM-13) | Rôle OWNER à la première validation, conservé en cas de suspension ; motif obligatoire, visible du propriétaire, dans l'e-mail mais pas dans le SMS | Validé (14/12/2026) |
| Notifications de décision (13.2) | Enregistrées dans l'application, plus SMS et e-mail vers les coordonnées prouvées ; centre de notifications au lot 3 (F-CLI-55) | Validé (14/12/2026) |
| Décisions simultanées (F-ADM-11) | Chaque décision porte la version lue ; la seconde, ou une décision sur un dossier modifié entre-temps, reçoit 409 | Validé (14/12/2026) |
| Modification d'un établissement validé (F-PRO-02) | Libre et immédiate, nom compris, sans approbation. NINEA ou RCCM modifié (numéro ou pièce) : badge retiré et journalisé, établissement dans « À traiter », toujours validé et en ligne | Validé (14/12/2026) |
| Contact de l'assistance (F-ADM-10) | Sera donné plus tard par le porteur du projet : ne plus le redemander. Paramètres `support.email` et `support.phone` vides, aucun contact ajouté aux messages d'ici là | À fournir |
| Profil de l'établissement (F-PRO-02) | Type non modifiable ; adresse de la page inchangée si le nom change ; services : lavage, gardiennage, livraison ; seulement « accepte le paiement direct », l'acompte sécurisé au lot 3 ; page publique à la 2.9 | Validé (14/12/2026) |
| Horaires (F-PRO-02) | Par jour : fermé, 24 h/24, ou une ouverture avant la fermeture dans la même journée ; « Appliquer à tous les jours » ; le passage de minuit attendra | Validé (14/12/2026) |
| Établissement suspendu (F-ADM-13) | Profil et photos en lecture seule | Validé (15/12/2026) |
| Établissement validé qui complète NINEA et RCCM | Il apparaît aussi dans « À traiter » ; l'administrateur attribue le badge ou clôt le contrôle sans badge | Validé (15/12/2026) |
| Simplicité des formulaires | Règle non négociable ajoutée à CLAUDE.md : n'est obligatoire que ce qu'exige une règle du cahier des charges ou la sécurité | Validé (14/12/2026) |
| Champs obligatoires d’un établissement (F-PRO-01) | Type (conditionne l'offre, 10.1), nom (page et adresse uniques, 10.1), ville (recherche F-CLI-11), CNI du gérant pour valider. Adresse, téléphone (par défaut celui du compte), quartier, GPS, description, NINEA, RCCM, photos : facultatifs | Validé (15/12/2026) |
| Véhicules (2.6) | VIN facultatif (obligatoire seulement pour les imports, lot 8) ; carte grise, assurance et visite technique facultatives, avec un badge « documents vérifiés » sur l'annonce ; 3 photos minimum | Validé (14/12/2026) |
| Pièce d'identité du client au guichet (F-CLI-05, lot 3) | Contrôlable aussi par l'établissement | Validé (14/12/2026) |
| Véhicule pas encore immatriculé (RG-03, F-PRO-10) | Case « Pas encore immatriculé » : le VIN devient obligatoire. Plaque et VIN normalisés, uniques parmi les véhicules ni supprimés ni vendus. Une annonce de location exigera une plaque (à vérifier à la 2.7) | Validé (15/12/2026) |
| Année, carburant et boîte (F-PRO-10) | Facultatifs pour enregistrer le véhicule, obligatoires pour publier une annonce (2.7) : recherche (F-CLI-11) et titre (SEO-03) | Validé (15/12/2026) |
| Modèle absent : décision de l'administrateur (F-ADM-02) | Depuis « À traiter » : ajouter le modèle au référentiel (les véhicules saisis avec la même marque et le même nom sont rattachés) ou rattacher à un modèle existant | Validé (15/12/2026) |
| Statut « vendu » (RG-32, F-PRO-43, lot 4) | Il fermera aussi les annonces du véhicule ; aujourd'hui il libère la plaque et le VIN | Validé (15/12/2026) |
| Places par modèle (F-PRO-10) | Valeurs initiales de la migration V19, listées dans `referentiels.md`, modifiables dans l'écran des référentiels | À relire |
| Badge « documents vérifiés » (F-PRO-12) | Carte grise, assurance et visite technique validées et non expirées ; une nouvelle pièce du même type remplace l'ancienne et repasse en vérification. Un refus prévient le propriétaire (application, e-mail, SMS) ; le SMS dit seulement « un document a été refusé, consultez votre espace » ; document, véhicule et motif sont dans l'application et l'e-mail | Validé (15/12/2026) |
| Limites des véhicules (SEC-04, SEC-06) | Paramètres : 3 photos pour publier, 15 au plus, plus grand côté 2 000 px, 20 documents déposés par véhicule | Validé (15/12/2026) |
| Véhicules d'un établissement suspendu (F-ADM-13) | En lecture seule | Validé (15/12/2026) |
| Annonce suspendue par son propriétaire, sans badge (F-PRO-24, 9.6) | La remise en ligne repasse par la modération : la suspension permet de changer le véhicule | Validé (15/12/2026) |
| Annonce en ligne sans badge : champs figés (F-PRO-24) | Marque, modèle, année, immatriculation (VIN si non immatriculé), noms des options et historique d'entretien ; les prix restent immédiats | Validé (15/12/2026) |
| Retrait d'une annonce (9.6) | Le propriétaire peut retirer (archiver) une annonce quel que soit son statut | Validé (15/12/2026) |
| Véhicule « inactif » (F-PRO-10) | Ses annonces sont masquées, comme pour un véhicule vendu | Validé (15/12/2026) |
| Recherche par mot-clé (F-CLI-11) | Champ facultatif sur le titre de l'annonce, en plus des filtres du cahier des charges | Validé (15/12/2026) |
| Limite de requêtes (SEC-04) | Passée de 100 à 300 par minute et par adresse (migration V25) : plusieurs utilisateurs derrière une même adresse d'opérateur mobile | Validé (15/12/2026) |
| Image de partage (SEO-04/MKT-13) | La première photo de l'annonce sert ; image générée avec Syne/Figtree reportée | Validé (15/12/2026) ; image générée au lot 6 |
| Annonces « à la une » de l'accueil (F-CLI-10) | Les plus récentes tant que les mises en avant sont désactivées | Validé (15/12/2026) |
| Établissements populaires (F-CLI-10) | Ceux qui ont le plus d'annonces, faute d'avis | Validé (15/12/2026) |
| Adresse d'un établissement (SEO-02) | Elle ne change pas quand le nom change : plus simple, et aucun lien cassé (écart assumé avec SEO-02) | Validé (15/12/2026) |
| Base de commission d'une location (8.2, 3.1) | Location + chauffeur + options − remise de durée. Exclus : caution et frais de service | Validé (15/12/2026) |
| Taux en points de base (3.1) | 1 000 = 10 %, 250 = 2,5 % ; calcul en entiers, arrondi à l'unité inférieure (RG-01) | À valider |
| Paiement direct, commission (8.4, 3.1) | Taux figé à la création de la réservation ; commission créée à l'encaissement, sur le montant réellement reçu | Validé (15/12/2026) |
| Mode mixte, petit acompte (8.1, 3.1) | Si l'acompte est inférieur à la commission, tout l'acompte est retenu et l'établissement doit le reste (test : acompte de 5 % sur l'exemple 8.3) | Validé (15/12/2026) |
| Absence du client (8.4, 3.6) | `NON_PRESENTE` 2 h après le début (réglable), sans commission ; après 2 absences, plus de paiement direct sans acompte (`no_show_count`) | Validé (15/12/2026) |
| Client qui répond « non » à la confirmation d'encaissement (8.4, 3.6) | Alerte dans « À traiter » et commission bloquée, en attendant les litiges du lot 5 | Validé (15/12/2026) |
| Libération des fonds (8.7, lot 3) | Actions de l'établissement « Véhicule remis » (`CONFIRMEE` → `EN_COURS`) et « Véhicule rendu » (`EN_COURS` → `TERMINEE`), sans photos ; fonds libérés au retour, ou automatiquement après un délai réglable (48 h après la fin prévue). Aucun statut n'est déduit d'une date | Validé (15/12/2026) |
| Exports CSV (F-ADM-30, F-PRO-61) | Séparateur « ; », UTF-8 avec BOM, pour Excel en français ; pas de fichier Excel | Validé (15/12/2026) |
| Prorata hebdomadaire et mensuel (RG-13, 3.1) | Prix du forfait × jours ÷ 7 (ou 30), arrondi à l'unité inférieure ; un forfait plus cher que le prix par jour est ignoré | À valider |
| Chauffeur (RG-13, 3.1) | Facturé au prix de l'annonce par jour, sans remise de durée | À valider |
| Frais de service (8.2, 3.1) | Pris sur la base de commission, ajoutés au total ; pour un paiement direct, l'application passe 0 (la plateforme ne peut pas les encaisser) | À valider |
| Taux de commission, saisie (3.2, F-ADM-31) | L'API parle en points de base ; les écrans affichent et saisissent des pourcentages (ex. 2,5 %) | Validé (15/12/2026) |
| Frais de service et paiement direct (8.2, UX-04) | Frais de service à 0 en paiement direct. À revoir si les frais de service passent au-dessus de 0 % : écart de prix entre les modes | Validé (15/12/2026), à revoir si > 0 % |
| Historique des taux (3.2) | Un taux ne se modifie jamais (la base le refuse) : un nouveau taux ferme l'ancien. Pas de chevauchement pour un même type et un même établissement (contrainte en base). Un nouveau taux s'applique tout de suite, ou à une date d'effet future ; il remplace un taux programmé non encore en vigueur | À valider |
| Contrôles des taux (3.2) | Taux de 0 à 100 % ; plafond positif, réservé à la vente ; date d'effet jamais dans le passé | À valider |
| Retrait d'un taux (3.2) | Possible pour un taux programmé (le précédent reprend) ou propre à un établissement (le taux par défaut reprend) ; jamais pour le taux par défaut ni pour l'historique | À valider |
| Paramètres généraux (F-ADM-50, 3.2) | Tous les réglages modifiables d'un coup, contrôlés selon leur type (entier positif, booléen, JSON valide…), tout ou rien, journalisés ; les modules (`feature.`) et le référencement (`seo.`) restent sur leurs écrans | À valider |
| Journal d'audit (F-ADM-53, 3.2) | Consultable par l'administrateur, du plus récent au plus ancien, filtres par personne, action, type d'élément et période, 50 lignes par page (200 au plus) | À valider |
| Retrait d'un taux (3.2, précision validée) | Un taux programmé est supprimé ; un taux propre à un établissement déjà en vigueur est fermé (fin = maintenant) sans être supprimé, et l'établissement repasse au taux par défaut | Validé (15/12/2026) |
| Marge de préparation (3.3, RG-10) | Réglage par établissement (`rental_policies`), à défaut `rental.preparation_margin_minutes` (120 min). Copiée sur la réservation à sa création : la changer ne touche pas les réservations existantes. Elle fait partie de la période bloquée ; une location peut commencer à l'instant exact où la marge se termine | À valider |
| Réservation contre maintenance (3.3) | Une contrainte d'exclusion ne couvre qu'une table : verrou de la ligne du véhicule, contrôle de l'autre table, puis écriture ; les contraintes d'exclusion de chaque table restent le dernier rempart. Une maintenance ne peut pas couvrir une réservation active : le parking l'annule d'abord (erreur `MAINTENANCE_OVERLAP`, références citées) | À valider |
| Politique de l'établissement (3.3, F-PRO-05) | Marge, politique d'annulation (SOUPLE, MODEREE, STRICTE) et confirmation automatique sont facultatives ; sans saisie, valeurs des réglages `rental.preparation_margin_minutes`, `rental.default_cancellation_policy` (MODEREE), `rental.default_auto_confirm` (true). Le détail des remboursements par politique vient en 3.7 | À valider |
| Statut initial d'une réservation (3.3, 9.6) | Paiement en ligne ou acompte : EN_ATTENTE_PAIEMENT ; paiement direct : CONFIRMEE (confirmation automatique) ou EN_ATTENTE_CONFIRMATION. Les 4 statuts qui bloquent le calendrier : EN_ATTENTE_PAIEMENT, EN_ATTENTE_CONFIRMATION, CONFIRMEE, EN_COURS | À valider |
| Calendrier public (3.3, F-CLI-20) | `GET /public/listings/{id}/availability?from&to` renvoie seulement des périodes bloquées fusionnées (marge comprise), jamais la cause ; fenêtre au plus `rental.availability_max_days` (366) | À valider |
| Création publique d'une réservation (3.3) | Le service existe et est testé ; l'endpoint client (`POST /me/reservations`) arrive avec le paiement en 3.5, car le choix du mode de paiement en dépend | Prévu en 3.5 |
