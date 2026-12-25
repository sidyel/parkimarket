import { Routes } from '@angular/router';
import { ownerOnlyGuard } from './owner-only.guard';

/** Chargées avec le cadre : elles n'alourdissent pas les pages publiques (UX-23). */
export const ownerRoutes: Routes = [
  {
    path: '',
    loadComponent: () => import('./vehicles').then((m) => m.OwnerVehicles),
  },
  {
    path: 'profil',
    canActivate: [ownerOnlyGuard],
    loadComponent: () => import('./owner-space').then((m) => m.OwnerSpace),
  },
  {
    path: 'tableau-de-bord',
    loadComponent: () => import('./owner-dashboard').then((m) => m.OwnerDashboard),
  },
  {
    path: 'statistiques',
    loadComponent: () => import('./owner-stats').then((m) => m.OwnerStatsPage),
  },
  {
    path: 'liens',
    loadComponent: () => import('./owner-share-links').then((m) => m.OwnerShareLinks),
  },
  {
    path: 'reservations',
    loadComponent: () => import('./owner-reservations').then((m) => m.OwnerReservations),
  },
  {
    path: 'reservations/:id/remise',
    loadComponent: () => import('./owner-check-in').then((m) => m.OwnerCheckIn),
  },
  {
    path: 'reservations/:id/retour',
    loadComponent: () => import('./owner-check-out').then((m) => m.OwnerCheckOut),
  },
  {
    path: 'guichet',
    loadComponent: () => import('./owner-counter').then((m) => m.OwnerCounter),
  },
  {
    path: 'scanner',
    loadComponent: () => import('./owner-scan').then((m) => m.OwnerScan),
  },
  {
    path: 'places',
    loadComponent: () => import('./owner-spots').then((m) => m.OwnerSpots),
  },
  {
    path: 'avis',
    loadComponent: () => import('./owner-reviews').then((m) => m.OwnerReviews),
  },
  {
    path: 'ventes',
    loadComponent: () => import('./owner-sales').then((m) => m.OwnerSales),
  },
  {
    path: 'visibilite',
    loadComponent: () => import('./owner-visibility').then((m) => m.OwnerVisibility),
  },
  {
    path: 'messages',
    loadComponent: () => import('./owner-messages').then((m) => m.OwnerMessages),
  },
  {
    path: 'messages/nouveau',
    loadComponent: () => import('./owner-new-conversation').then((m) => m.OwnerNewConversation),
  },
  {
    path: 'messages/:id',
    loadComponent: () => import('./owner-messages').then((m) => m.OwnerMessages),
  },
  {
    path: 'finances',
    canActivate: [ownerOnlyGuard],
    loadComponent: () => import('./owner-finances').then((m) => m.OwnerFinances),
  },
  {
    path: 'finances/reglements/:id',
    data: { audience: 'owner' },
    canActivate: [ownerOnlyGuard],
    loadComponent: () =>
      import('../shared/settlement-sheet/settlement-sheet').then((m) => m.SettlementSheetPage),
  },
  {
    path: 'equipe',
    canActivate: [ownerOnlyGuard],
    loadComponent: () => import('./owner-team').then((m) => m.OwnerTeam),
  },
  {
    path: 'annonces',
    loadComponent: () => import('./listings').then((m) => m.OwnerListings),
  },
  {
    path: 'annonces/nouvelle',
    loadComponent: () => import('./listing-editor').then((m) => m.ListingEditor),
  },
  {
    path: 'annonces/:id',
    loadComponent: () => import('./listing-editor').then((m) => m.ListingEditor),
  },
  {
    path: 'vehicules/nouveau',
    loadComponent: () => import('./vehicle-editor').then((m) => m.VehicleEditor),
  },
  {
    path: 'vehicules/:id/maintenance',
    loadComponent: () => import('./vehicle-maintenance').then((m) => m.VehicleMaintenance),
  },
  {
    path: 'vehicules/:id',
    loadComponent: () => import('./vehicle-editor').then((m) => m.VehicleEditor),
  },
];
