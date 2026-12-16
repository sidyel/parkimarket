import { Routes } from '@angular/router';

/** Chargées avec le cadre : elles n'alourdissent pas les pages publiques (UX-23). */
export const ownerRoutes: Routes = [
  {
    path: '',
    loadComponent: () => import('./vehicles').then((m) => m.OwnerVehicles),
  },
  {
    path: 'profil',
    loadComponent: () => import('./owner-space').then((m) => m.OwnerSpace),
  },
  {
    path: 'reservations',
    loadComponent: () => import('./owner-reservations').then((m) => m.OwnerReservations),
  },
  {
    path: 'finances',
    loadComponent: () => import('./owner-finances').then((m) => m.OwnerFinances),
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
    path: 'vehicules/:id',
    loadComponent: () => import('./vehicle-editor').then((m) => m.VehicleEditor),
  },
];
