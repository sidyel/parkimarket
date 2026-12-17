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
  { path: 'espace/reservations', renderMode: RenderMode.Client },
  { path: 'espace/tableau-de-bord', renderMode: RenderMode.Client },
  { path: 'espace/vehicules/:id/maintenance', renderMode: RenderMode.Client },
  { path: 'espace/finances', renderMode: RenderMode.Client },
  { path: 'espace/finances/reglements/:id', renderMode: RenderMode.Client },
  { path: 'espace/equipe', renderMode: RenderMode.Client },
  // Lot 3 : pages du client connecté, ouvertes aussi par le lien d'une notification.
  { path: 'reserver/:code', renderMode: RenderMode.Client },
  { path: 'mes-reservations', renderMode: RenderMode.Client },
  { path: 'mes-reservations/:id', renderMode: RenderMode.Client },
  { path: 'mes-notifications', renderMode: RenderMode.Client },
  { path: 'mes-paiements', renderMode: RenderMode.Client },
  { path: 'mock-paiement/:reference', renderMode: RenderMode.Client },
  { path: 'mes-etablissements', renderMode: RenderMode.Client },
  { path: 'mes-etablissements/:id', renderMode: RenderMode.Client },
  { path: 'mes-etablissements/:id/corriger', renderMode: RenderMode.Client },
  { path: 'admin/**', renderMode: RenderMode.Client },
  { path: 'inscription', renderMode: RenderMode.Client },
  { path: 'verification', renderMode: RenderMode.Client },
  // Rendu à la demande : les drapeaux de fonctionnalités changent sans redéploiement (9.7).
  { path: '**', renderMode: RenderMode.Server },
];
