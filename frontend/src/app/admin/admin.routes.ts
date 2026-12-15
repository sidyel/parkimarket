import { Routes } from '@angular/router';

/** Chargées avec le cadre : elles n'alourdissent pas les pages publiques (UX-23). */
export const adminRoutes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'a-traiter' },
  {
    path: 'a-traiter',
    loadComponent: () => import('./inbox/inbox').then((m) => m.Inbox),
  },
  {
    path: 'etablissements',
    loadComponent: () => import('./parkings/parkings').then((m) => m.AdminParkings),
  },
  {
    path: 'etablissements/:id',
    loadComponent: () => import('./parkings/parking').then((m) => m.AdminParkingFile),
  },
  {
    path: 'vehicules/:id',
    loadComponent: () => import('./vehicles/vehicle').then((m) => m.AdminVehicle),
  },
  {
    path: 'annonces/:id',
    loadComponent: () => import('./listings/listing').then((m) => m.AdminListing),
  },
  {
    path: 'referentiels',
    loadComponent: () => import('./referentials/referentials').then((m) => m.AdminReferentials),
  },
  {
    path: 'utilisateurs',
    loadComponent: () => import('./users/users').then((m) => m.AdminUsers),
  },
  {
    path: 'utilisateurs/:id',
    loadComponent: () => import('./users/user').then((m) => m.AdminUser),
  },
  {
    path: 'referencement',
    loadComponent: () => import('./seo/seo').then((m) => m.AdminSeo),
  },
  {
    path: 'modules',
    loadComponent: () => import('./modules/modules').then((m) => m.AdminModules),
  },
];
