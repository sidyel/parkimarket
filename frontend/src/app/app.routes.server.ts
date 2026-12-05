import { RenderMode, ServerRoute } from '@angular/ssr';

export const serverRoutes: ServerRoute[] = [
  // Rendu à la demande : les drapeaux de fonctionnalités changent sans redéploiement (9.7).
  { path: '**', renderMode: RenderMode.Server },
];
