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
| `docker-compose.yml` | PostgreSQL et Mailpit pour le développement |
| `.env.example` | Variables d'environnement à copier dans `.env` |

Les dossiers `backend/` et `frontend/` seront créés par Claude Code au lot 0.

## 1. Installer les outils (une seule fois)

- **Git**
- **Java 21** (JDK, par exemple Eclipse Temurin)
- **Node.js**, version LTS
- **Docker Desktop**
- **Claude Code**, avec un abonnement Claude payant ou un compte Anthropic Console :
  - macOS, Linux, WSL : `curl -fsSL https://claude.ai/install.sh | bash`
  - Windows PowerShell : `irm https://claude.ai/install.ps1 | iex`
  - Vérifier avec `claude --version` dans un nouveau terminal.

## 2. Préparer le projet

```bash
cd parkimarket
cp .env.example .env
git init
git add .
git commit -m "chore: cahier des charges et consignes Claude Code"
docker compose up -d
```

Conseil : crée un dépôt **privé** sur GitHub et pousse-y le projet, pour garder un historique sûr.

## 3. Lancer le lot 0

```bash
claude
```

Au premier lancement, Claude Code demande de se connecter. Ensuite, colle la demande du **lot 0**
depuis `docs/prompts.md`. Claude Code présente son plan : lis-le, corrige si besoin, puis valide.

## 4. Bonnes habitudes

- Un lot à la fois, et vérifie chaque fonctionnalité quand Claude Code s'arrête.
- Tape `/clear` entre deux lots pour repartir d'une conversation propre.
- Ne valide pas une étape si les tests ne passent pas.
- Quand tu prends une décision (agrégateur de paiement, prix…), note-la dans
  `docs/questions-ouvertes.md` : Claude Code la lira.
- Si tu modifies le cahier des charges en ligne, exporte-le de nouveau en Markdown dans
  `docs/cahier-des-charges.md`.
