import { RenderMode, ServerRoute } from '@angular/ssr';

export const serverRoutes: ServerRoute[] = [
  // Formulaires de compte : rendus dans le navigateur, sans intérêt pour le référencement.
  { path: 'connexion', renderMode: RenderMode.Client },
  { path: 'mot-de-passe-oublie', renderMode: RenderMode.Client },
  { path: 'mon-compte', renderMode: RenderMode.Client },
  { path: 'changer-mot-de-passe', renderMode: RenderMode.Client },
  { path: 'admin', renderMode: RenderMode.Client },
  { path: 'etablissements/demande', renderMode: RenderMode.Client },
  { path: 'espace', renderMode: RenderMode.Client },
  { path: 'espace/profil', renderMode: RenderMode.Client },
  { path: 'espace/annonces', renderMode: RenderMode.Client },
  { path: 'espace/annonces/nouvelle', renderMode: RenderMode.Client },
  { path: 'espace/annonces/:id', renderMode: RenderMode.Client },
  { path: 'espace/vehicules/nouveau', renderMode: RenderMode.Client },
  { path: 'espace/vehicules/:id', renderMode: RenderMode.Client },
  { path: 'mes-etablissements', renderMode: RenderMode.Client },
  { path: 'mes-etablissements/:id', renderMode: RenderMode.Client },
  { path: 'mes-etablissements/:id/corriger', renderMode: RenderMode.Client },
  { path: 'admin/**', renderMode: RenderMode.Client },
  { path: 'inscription', renderMode: RenderMode.Client },
  { path: 'verification', renderMode: RenderMode.Client },
  // Rendu à la demande : les drapeaux de fonctionnalités changent sans redéploiement (9.7).
  { path: '**', renderMode: RenderMode.Server },
];
