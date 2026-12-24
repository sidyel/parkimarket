# ParkiMarket – consignes pour Claude Code

Marketplace sénégalaise de véhicules : des établissements (parkings, concessions, agences de location,
vendeurs internationaux) publient des véhicules à louer ou à vendre et des places de parking ; les clients
réservent, achètent, publient des appels d'offres et paient soit en **paiement sécurisé** (argent bloqué
sur la plateforme), soit en **paiement direct** à l'établissement. La plateforme prend une commission
dont le taux est **toujours fixé par l'administrateur**.

## Source de vérité

- `docs/cahier-des-charges.md` est la référence fonctionnelle et technique. Lis la section utile avant
  chaque tâche. Cite toujours les identifiants (F-CLI-xx, F-PRO-xx, F-ADM-xx, F-INT-xx, F-AO-xx, RG-xx,
  SEC-xx, ENF-xx) dans les commits, les noms de tests et les commentaires utiles.
- `docs/avancement.md` : état des lots. Mets-le à jour à la fin de chaque fonctionnalité.
- `docs/questions-ouvertes.md` : en cas de doute sur une règle, n'invente pas. Note la question ici,
  applique la valeur par défaut du cahier des charges et continue.
- Sections clés : 8 (paiements et commissions), 9 (règles de gestion, cycles de vie, drapeaux de
  fonctionnalités), 10 (modèle de données), 11 (API), 12 (architecture), 13 (sécurité),
  14 (identité visuelle, règles UX-xx), 15 (référencement Google et Meta, règles SEO-xx et MKT-xx),
  16 (lots).
- `docs/charte/` : la charte graphique « Dakar moderne » (README = règles, `tokens.css`, `tokens.json`,
  classes de référence dans `components/bundle.css`, un README et un aperçu HTML par composant).
- `docs/maquettes/` : maquettes HTML des écrans clés (voir leur README). Ce sont des références
  visuelles, pas du code à copier.

## Stack

| Partie | Choix |
| --- | --- |
| Backend | Spring Boot (dernière version stable), Java 21 minimum, Maven Wrapper (`./mvnw`) |
| Base | PostgreSQL 16 + extensions `btree_gist`, `pg_trgm`, migrations Flyway uniquement |
| Frontend | Angular 21 avec SSR, composants standalone, signals, PrimeNG 21 (MIT), SCSS, `@ngx-translate/core`, `@lucide/angular`. Ne pas passer à Angular 22 ni à PrimeNG 22 sans accord. Compatible Node 20.19 en local ; Node 24 dans Docker et la CI |
| API | REST `/api/v1`, OpenAPI via springdoc ; client Angular généré (`npm run api:generate`) |
| Tests | JUnit 5, Mockito, Testcontainers ; tests unitaires Angular ; Playwright pour les parcours |
| Local | `docker-compose.yml` : PostgreSQL + Mailpit. En dev, les fichiers sont stockés sur disque (`./data/uploads`) derrière l'interface `FileStorage` (au lieu de MinIO, prévu en 12.1) ; Cloudinary en production |

Package racine Java : `sn.parkimarket`. Un package par module métier (voir cahier des charges 12.2), et
dans chaque module : `api/`, `application/`, `domain/`, `infrastructure/`. Un module n'appelle jamais le
repository d'un autre module : il passe par son service.

## Commandes

```bash
docker compose up -d                                   # PostgreSQL (5432) + Mailpit (8025)
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev   # API :8080, /swagger-ui
cd backend && ./mvnw verify                            # tests, format, couverture ; Docker requis
cd backend && ./mvnw spotless:apply                    # formate le code Java
cd frontend && npm ci                                  # première installation
cd frontend && npm start                               # http://localhost:4200 (proxy vers :8080)
cd frontend && npm test && npm run lint && npm run build
cd frontend && npm run format                          # formate le code (Prettier)
cd frontend && npm run e2e                             # parcours Playwright (docker compose up -d requis ; PW_CHANNEL=msedge pour Edge ; DB_PORT=5433 si le port 5432 est pris par un autre projet)
cd frontend && npm run api:generate                    # après tout changement d'API (backend lancé)
docker compose --profile app up -d --build             # application complète (:4200 et :8080)
docker compose --profile app down                      # arrête tout (les volumes sont conservés)
```

Sous PowerShell, remplacer `./mvnw` par `.\mvnw.cmd` et mettre les options `-D…` entre guillemets.
Les tests d'intégration sont les classes `*IT` ; `src/app/api` est généré, ne pas le modifier à la main.

Mets à jour cette section si tu ajoutes ou changes une commande.

## Façon de travailler

1. Un lot à la fois (`docs/prompts.md`), et dans un lot une fonctionnalité à la fois.
2. Commence par un plan court (migrations, classes, endpoints, écrans, tests) et attends la validation.
3. Ordre pour chaque fonctionnalité : migration Flyway → entités et règles du domaine → service + tests
   unitaires → contrôleur + tests d'intégration (Testcontainers) → `api:generate` → écrans Angular.
4. Une fonctionnalité n'est finie que si `./mvnw verify`, `npm test`, `npm run lint` et `npm run build`
   passent. Puis un commit : `feat(rental): F-CLI-20 choix des dates (RG-10, RG-11)`.
5. Arrête-toi après chaque fonctionnalité pour que je vérifie, sauf si je dis de continuer.
6. À la clôture de chaque lot, fais un tableau de vérification de chaque fonctionnalité et règle de la ligne
   du lot (16.1) et des lignes de 13.2 concernées, avec l'état réel dans le code et le test qui le prouve.
   Un lot n'est présenté comme terminé que si tout y est « Fait » ou explicitement reporté avec mon accord.

## Règles qui ne se négocient pas

- **Processus et ports** : n'arrête jamais un programme que tu n'as pas lancé toi-même (arrêt par numéro de processus
  de ce que tu as démarré, jamais « tout ce qui écoute sur le port »). Si un port est occupé, utilise un autre port
  pour les tests.
- **Routes** : après tout ajout de route, lance en local les tests d'accès (`OwnerRoutesAccessIT` et équivalents) avant
  de pousser.

- **Simplicité** : tout doit être le plus simple possible pour les clients et les établissements.
  - Un champ n'est obligatoire que si une règle du cahier des charges ou la sécurité l'exige. Tout le reste
    est facultatif et peut être complété plus tard.
  - Les pièces et informations qui renforcent la confiance (NINEA, RCCM, documents du véhicule…) ne
    bloquent jamais : elles donnent un badge ou une mise en valeur.
  - Valeurs par défaut et préremplissage partout où c'est possible (catégorie et places d'après le modèle,
    ville d'après l'établissement…).
  - Formulaires courts, pensés pour un téléphone, en plusieurs petites étapes si besoin.
  - Avant chaque étape, signale dans le plan tout champ ou toute étape obligatoire, avec la règle qui le
    justifie. Sans justification, il devient facultatif.
- **Aucun taux ni prix dans le code.** Commissions, prix des abonnements, frais, seuils, délais : tout
  vient de la base (`commission_rates`, `subscription_plans`, `settings`), modifiable par l'admin. Les
  valeurs du cahier des charges ne servent qu'aux données initiales (migration de seed) et aux tests.
- **Modules activables** : tout contrôleur d'un module activable (abonnements, mises en avant, appels
  d'offres, imports, modes de paiement) porte `@RequiresFeature`. Un module reste dans la liste des modules
  non implémentés (`ImplementedFeatures`) tant que son code n'existe pas, et l'API refuse de l'activer ; le
  lot qui le construit le retire de cette liste.
- **Drapeaux de fonctionnalités** (section 9.7) : `subscriptions` et `promotions` désactivés au lancement,
  `payment.secure` et `payment.direct` activés. Un module désactivé est fermé côté API (pas seulement
  masqué côté Angular). Jamais les deux modes de paiement désactivés en même temps.
- **Argent** : montants en `long` (FCFA, pas de décimales), jamais `double` ni `float`. Arrondi de
  commission à l'unité inférieure. Taux et montants figés sur la transaction à sa création.
- **Dates** : `Instant` en Java, stockage UTC, affichage Africa/Dakar. Utilise un `Clock` injecté pour
  pouvoir tester le temps.
- **Pas de double réservation** : contrainte d'exclusion PostgreSQL (`tstzrange` + `btree_gist`) en plus
  du contrôle applicatif ; la violation devient l'erreur `RESERVATION_OVERLAP` (HTTP 409).
- **Statuts** : toute transition passe par une méthode du domaine qui refuse les transitions absentes
  de la section 9.6.
- **Sécurité** : contrôle d'accès côté serveur sur chaque endpoint, et contrôle d'appartenance (un
  établissement ne voit que ses données). Aucun secret dans le code : tout vient de `.env`.
- **Services externes** (paiement, SMS, stockage, e-mail) : toujours derrière une interface, avec une
  implémentation mock activée par le profil `dev`.
- **Migrations** : ne jamais modifier une migration déjà commitée ; en créer une nouvelle.
- **Langue** : classes, méthodes, tables et colonnes en anglais ; valeurs des enums métier telles
  qu'écrites dans le cahier des charges (`CONFIRMEE`, `EN_ATTENTE_ESPECES`…) ; tous les textes affichés
  passent par `fr.json`, jamais en dur dans un composant.
- **Design** (section 14 et `docs/charte/README.md`, à lire avant tout écran) : couleurs, rayons,
  espacements et polices uniquement via les variables CSS de `tokens.css` (copié dans
  `frontend/src/styles/tokens.css`) ; PrimeNG thématisé avec ces tokens ; polices Syne + Figtree ;
  icônes `@lucide/angular` ; un seul bouton terracotta par écran ; montants avec espaces insécables
  (pipe Angular dédié). Reproduis les maquettes fidèlement : ne remplace jamais la charte par le style
  par défaut d'une bibliothèque, et n'ajoute ni dégradé, ni emoji, ni police générique.
- **SEO et mesure** (section 15) : pages publiques rendues côté serveur avec `title`, `meta
  description`, `canonical`, Open Graph et JSON-LD ; URL lisibles en français ; balises Google et Meta
  chargées seulement après consentement ; identifiants (GTM, GA4, Pixel) lus depuis la base, jamais
  dans le code ; chaque événement Pixel et API Conversions partage le même `event_id`.
- **Neutralité** : les appels d'offres d'organisations politiques suivent exactement les mêmes règles que
  les autres (RG-65).
