# ParkiMarket

Marketplace de véhicules pour le Sénégal : location, vente, places de parking, vente depuis l'étranger
et appels d'offres. Backend Spring Boot, frontend Angular, développé avec Claude Code.

## Contenu du dépôt

| Fichier | Rôle |
| --- | --- |
| `CLAUDE.md` | Consignes que Claude Code lit au début de chaque session |
| `docs/cahier-des-charges.md` | Cahier des charges complet (copie de la version en ligne) |
| `docs/prompts.md` | Demandes à coller dans Claude Code, lot par lot |
| `docs/avancement.md` | État d'avancement, tenu à jour par Claude Code |
| `docs/questions-ouvertes.md` | Décisions à prendre |
| `docs/charte/` | Charte graphique « Dakar moderne » : couleurs, polices, composants |
| `docs/maquettes/` | Maquettes des écrans clés |
| `docker-compose.yml` | PostgreSQL et Mailpit ; application complète avec le profil `app` |
| `.env.example` | Variables d'environnement à copier dans `.env` |
| `backend/` | API Spring Boot (Java 21, Maven Wrapper) |
| `frontend/` | Application Angular 21 avec rendu serveur |
| `.github/workflows/ci.yml` | Intégration continue : build, tests, lint, images Docker |

## 1. Installer les outils (une seule fois)

- **Git**
- **Java 21** (JDK, par exemple Eclipse Temurin)
- **Node.js 20.19 ou plus récent** (`^20.19.0 || ^22.12.0 || >=24.0.0`, voir `engines` dans
  `frontend/package.json`). Le projet doit rester utilisable avec Node 20.19 en local ; Node 24 est
  utilisé uniquement dans les images Docker et la CI. `npm` refuse d'installer une dépendance
  incompatible avec votre version (`engine-strict`).
- **Docker Desktop** (nécessaire aussi pour les tests d'intégration)

## 2. Lancer en développement

```bash
cp .env.example .env            # facultatif : le profil dev a des valeurs par défaut
docker compose up -d            # PostgreSQL et Mailpit

cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

cd frontend                     # dans un second terminal
npm ci
npm start
```

| Adresse | Contenu |
| --- | --- |
| http://localhost:4200 | Application |
| http://localhost:8080/swagger-ui | Documentation de l'API (profil `dev` seulement, fermée en production) |
| http://localhost:8080/actuator/health | État de l'API |
| http://localhost:8025 | E-mails reçus par Mailpit |

En `dev`, aucun SMS n'est envoyé : le code à usage unique s'affiche dans les logs du backend
(« SMS simulé vers … »). Les codes envoyés par e-mail arrivent dans Mailpit.

Les clés des jetons sont créées dans `backend/secrets/` au premier démarrage en `dev`. Pour obtenir un
compte administrateur, renseignez `ADMIN_PHONE` et `ADMIN_PASSWORD` dans `.env` avant de lancer le
backend : le compte est créé s'il n'existe aucun administrateur, et son mot de passe devra être changé
à la première connexion. En production, les clés (`JWT_PRIVATE_KEY_PATH`, `JWT_PUBLIC_KEY_PATH`) sont
obligatoires.

`npm start` met du temps à servir la première page (environ une à deux minutes la toute première
fois, moins ensuite) ; les suivantes sont immédiates. La bibliothèque d'icônes est volontairement
exclue de la pré-compilation du serveur de développement (`prebundle.exclude` dans `angular.json`) :
sans cela, le rendu serveur dépasse le délai de 60 secondes au premier démarrage.

## 3. Lancer l'application complète dans Docker

```bash
docker compose --profile app up -d --build
docker compose --profile app down
```

Nginx (port 4200) sert les fichiers statiques, relaie `/api` vers le backend et les pages vers le
serveur de rendu Angular. Le backend y tourne avec le profil `dev` (services externes simulés) : cette
configuration sert à essayer l'application en local, pas à la mettre en production.

## 4. Vérifier avant de valider

```bash
cd backend && ./mvnw verify
cd frontend && npm test && npm run lint && npm run build
```

Après un changement d'API, backend lancé : `cd frontend && npm run api:generate`.

Parcours de bout en bout (Playwright), avec `docker compose up -d` : `cd frontend && npm run e2e`. Ils
démarrent leur propre API (port 8081) et leur propre site (port 4201) sur une base `parkimarket_e2e`
recréée à chaque lancement ; votre base de développement n'est jamais touchée. Sans navigateur
Playwright, utilisez celui de la machine : `PW_CHANNEL=msedge npm run e2e`.

## 5. Travailler avec Claude Code

- Les demandes de chaque lot sont dans `docs/prompts.md`.
- Un lot à la fois, et vérifiez chaque fonctionnalité quand Claude Code s'arrête.
- Tapez `/clear` entre deux lots pour repartir d'une conversation propre.
- Ne validez pas une étape si les tests ne passent pas.
- Quand vous prenez une décision (agrégateur de paiement, prix…), notez-la dans
  `docs/questions-ouvertes.md`.
- Si vous modifiez le cahier des charges en ligne, exportez-le de nouveau en Markdown dans
  `docs/cahier-des-charges.md`.
