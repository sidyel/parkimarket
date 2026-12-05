# Demandes à copier dans Claude Code, lot par lot

Lance `claude` à la racine du projet, puis colle le bloc du lot en cours. Entre deux lots, tape `/clear`
pour repartir d'une conversation propre (CLAUDE.md et la documentation sont relus à chaque fois).

---

## Lot 0 – Socle

```
Lis CLAUDE.md, docs/avancement.md, docs/charte/README.md et les sections 12, 14 et 16 de
docs/cahier-des-charges.md. Regarde aussi docs/maquettes/Main.dc.html (accueil).
Réalise le lot 0 (socle). Montre-moi d'abord ton plan, puis avance étape par étape avec un commit par étape.

1. backend/ : génère un projet Spring Boot (dernière version stable, Java 21, Maven Wrapper,
   groupe sn.parkimarket, artefact backend) avec Web, Validation, Security, Data JPA, PostgreSQL,
   Flyway, Actuator, Mail, Lombok, ainsi que springdoc-openapi, MapStruct et Testcontainers.
   Utilise start.spring.io si tu y as accès, sinon écris le pom.xml avec les dernières versions stables.
2. Crée les packages des modules (section 12.2) avec un package-info.java chacun.
3. common/ : erreurs au format RFC 7807 avec un code métier (ApiException, GlobalExceptionHandler),
   PageResponse, configuration CORS (frontend local), Clock injecté en UTC, sécurité minimale
   (/api/v1/public/**, /actuator/health, /v3/api-docs/**, /swagger-ui/** ouverts ; le reste fermé).
4. Flyway V1 : extensions btree_gist et pg_trgm, tables settings et audit_logs ; données initiales
   des drapeaux de fonctionnalités de la section 9.7.
5. GET /api/v1/public/features qui renvoie les drapeaux, avec un test d'intégration Testcontainers.
6. Profils application-dev.yml (base du docker-compose, Mailpit, mocks) et application-test.yml.
7. frontend/ : crée l'application avec `npx @angular/cli@latest new frontend` (standalone, routing,
   SCSS, SSR si proposé). Ajoute PrimeNG, @ngx-translate/core avec src/assets/i18n/fr.json,
   ESLint et Prettier, un proxy de dev vers http://localhost:8080, les dossiers
   core/ shared/ api/ public/ client/ owner/ admin/.
   Applique la charte : copie docs/charte/tokens.css dans src/styles/tokens.css, charge Syne et
   Figtree, crée un preset PrimeNG basé sur ces tokens (ocean = primaire), installe lucide-angular,
   et crée les composants partagés Button, Badge et Field selon docs/charte/components/.
   Construis l'en-tête et le pied de page exactement comme dans docs/maquettes/Main.dc.html, et une
   page d'accueil provisoire qui affiche les drapeaux lus par un FeaturesService.
8. Script npm api:generate (openapi-generator-cli, cible typescript-angular) depuis
   http://localhost:8080/v3/api-docs vers src/app/api.
9. Dockerfile du backend et du frontend (Nginx), services backend et frontend ajoutés au
   docker-compose.yml sous un profil "app", et CI GitHub Actions (build + tests backend et frontend).
10. Mets à jour la section Commandes de CLAUDE.md, le README et docs/avancement.md.

C'est fini quand : docker compose up -d, ./mvnw verify, npm test, npm run lint et npm run build
passent ; http://localhost:4200 affiche l'accueil ; http://localhost:8080/swagger-ui fonctionne.
```

---

## Modèle pour les lots 1 à 8

Remplace `N` par le numéro du lot.

```
Lis CLAUDE.md et docs/avancement.md. Dans docs/cahier-des-charges.md, lis la ligne du lot N
(section 16.1) et toutes les fonctionnalités et règles qu'elle cite, ainsi que les parties
utiles des sections 9, 10, 11, 14 et 15. Pour chaque écran, suis docs/charte/README.md et la
maquette correspondante dans docs/maquettes/ si elle existe.
Propose un plan pour le lot N : ordre des fonctionnalités, migrations, entités, endpoints, écrans,
tests. Attends ma validation, puis implémente une fonctionnalité à la fois en suivant CLAUDE.md.
Arrête-toi après chaque fonctionnalité pour que je vérifie. À la fin, vérifie le critère
"Terminé quand" du lot et mets à jour docs/avancement.md.
```

## Points d'attention par lot

| Lot | À rappeler à Claude Code si besoin |
| --- | --- |
| 1 – Comptes | OTP via `MockSmsSender` (code visible dans les logs en dev) ; JWT RS256 avec clés lues depuis `.env` ; limitation de débit SEC-04 ; écran admin des drapeaux de fonctionnalités (section 9.7). |
| 2 – Catalogue | Établissement avec un `type` (PARKING, CONCESSION, AGENCE_LOCATION, VENDEUR_INTERNATIONAL) ; photos via `FileStorage` (disque en dev, WebP en 3 tailles) ; recherche avec `pg_trgm`. Écrans d'après `Main`, `Recherche` et `Fiche` dans docs/maquettes. SEO-01 à 09, SEO-22, JSON-LD (15.2), Open Graph (MKT-13), sitemap. |
| 3 – Location et argent | Réservation d'après la maquette `Fiche` (PaymentChoice + PriceSummary) et `Mobile` ; mesure GA4 et Meta (MKT-01, 02, 05, 10, 11) avec bandeau de consentement. Commencer par `PricingService` (pur, 100 % testé) ; contrainte d'exclusion ; paiement sécurisé avec `MockPaymentGateway` et fonds bloqués (section 8.7) ; paiement direct ; commissions ; soldes ; règlements avec compensation. Les 3 cas de l'exemple 8.3 doivent donner exactement les bons soldes. |
| 4 – Vente et social | Flux catalogue Meta (MKT-12), boutons WhatsApp (MKT-14), pages retirées ou vendues (SEO-06). Négociation (offres de prix) ; prix final saisi par l'établissement et confirmé par le client en paiement direct. |
| 5 – Opérations | Tableau de bord d'après la maquette `Espace`. États des lieux avec photos ; libération des fonds au check-out ; litiges qui bloquent les fonds. |
| 6 – Monétisation | Pages ville × catégorie et guides (SEO-20, 21), conversions Google Ads (MKT-04). Abonnements derrière le drapeau `subscriptions` : plans et prix créés par l'admin, date d'effet, délai de grâce (RG-70 à RG-75). |
| 7 – Appels d'offres | Offres scellées (RG-60) ; acceptation de plusieurs offres ; réservations groupées créées dans une seule transaction. |
| 8 – Vente internationale | Taux de change figé à la commande ; jalons de libération des fonds ; suivi d'expédition. Attendre les réponses aux questions ouvertes sur le séquestre et la douane. |
