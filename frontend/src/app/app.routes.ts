import { Routes } from '@angular/router';
import { authGuard, guestGuard, roleGuard } from './core/auth/guards';

export const routes: Routes = [
  { path: '', loadComponent: () => import('./public/home/home').then((m) => m.Home) },
  {
    path: 'connexion',
    canActivate: [guestGuard],
    loadComponent: () => import('./public/auth/login/login').then((m) => m.Login),
  },
  {
    path: 'mot-de-passe-oublie',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./public/auth/forgot-password/forgot-password').then((m) => m.ForgotPassword),
  },
  {
    path: 'mon-compte',
    canActivate: [authGuard],
    loadComponent: () => import('./client/account/account').then((m) => m.Account),
  },
  {
    path: 'changer-mot-de-passe',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./client/change-password/change-password').then((m) => m.ChangePassword),
  },
  {
    path: 'etablissements/demande',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./client/establishments/establishment-request').then((m) => m.EstablishmentRequest),
  },
  {
    path: 'espace',
    canActivate: [authGuard],
    loadComponent: () => import('./owner/owner-layout').then((m) => m.OwnerLayout),
    children: [
      {
        path: '',
        loadComponent: () => import('./owner/vehicles').then((m) => m.OwnerVehicles),
      },
      {
        path: 'profil',
        loadComponent: () => import('./owner/owner-space').then((m) => m.OwnerSpace),
      },
      {
        path: 'annonces',
        loadComponent: () => import('./owner/listings').then((m) => m.OwnerListings),
      },
      {
        path: 'annonces/nouvelle',
        loadComponent: () => import('./owner/listing-editor').then((m) => m.ListingEditor),
      },
      {
        path: 'annonces/:id',
        loadComponent: () => import('./owner/listing-editor').then((m) => m.ListingEditor),
      },
      {
        path: 'vehicules/nouveau',
        loadComponent: () => import('./owner/vehicle-editor').then((m) => m.VehicleEditor),
      },
      {
        path: 'vehicules/:id',
        loadComponent: () => import('./owner/vehicle-editor').then((m) => m.VehicleEditor),
      },
    ],
  },
  {
    path: 'mes-etablissements',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./client/establishments/establishment-list').then((m) => m.EstablishmentList),
  },
  {
    path: 'mes-etablissements/:id/corriger',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./client/establishments/establishment-request').then((m) => m.EstablishmentRequest),
  },
  {
    path: 'mes-etablissements/:id',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./client/establishments/establishment-dossier').then((m) => m.EstablishmentDossier),
  },
  {
    path: 'admin',
    canActivate: [authGuard, roleGuard('ADMIN')],
    loadComponent: () => import('./admin/layout/admin-layout').then((m) => m.AdminLayout),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'a-traiter' },
      {
        path: 'a-traiter',
        loadComponent: () => import('./admin/inbox/inbox').then((m) => m.Inbox),
      },
      {
        path: 'etablissements',
        loadComponent: () => import('./admin/parkings/parkings').then((m) => m.AdminParkings),
      },
      {
        path: 'etablissements/:id',
        loadComponent: () => import('./admin/parkings/parking').then((m) => m.AdminParkingFile),
      },
      {
        path: 'vehicules/:id',
        loadComponent: () => import('./admin/vehicles/vehicle').then((m) => m.AdminVehicle),
      },
      {
        path: 'annonces/:id',
        loadComponent: () => import('./admin/listings/listing').then((m) => m.AdminListing),
      },
      {
        path: 'referentiels',
        loadComponent: () =>
          import('./admin/referentials/referentials').then((m) => m.AdminReferentials),
      },
      {
        path: 'utilisateurs',
        loadComponent: () => import('./admin/users/users').then((m) => m.AdminUsers),
      },
      {
        path: 'utilisateurs/:id',
        loadComponent: () => import('./admin/users/user').then((m) => m.AdminUser),
      },
      {
        path: 'modules',
        loadComponent: () => import('./admin/modules/modules').then((m) => m.AdminModules),
      },
    ],
  },
  {
    path: 'inscription',
    loadComponent: () => import('./public/auth/register/register').then((m) => m.Register),
  },
  {
    path: 'verification',
    loadComponent: () => import('./public/auth/verify/verify').then((m) => m.Verify),
  },
  { path: '**', redirectTo: '' },
];
