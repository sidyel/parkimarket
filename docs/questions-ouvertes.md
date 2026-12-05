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
