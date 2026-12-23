import { Routes } from '@angular/router';

/** Chargées avec le cadre : elles n'alourdissent pas les pages publiques (UX-23). */
export const adminRoutes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'a-traiter' },
  {
    path: 'a-traiter',
    loadComponent: () => import('./inbox/inbox').then((m) => m.Inbox),
  },
  {
    path: 'reservations/:id',
    loadComponent: () => import('./reservations/reservation').then((m) => m.AdminReservationPage),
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
    path: 'identites',
    loadComponent: () => import('./identities/identities').then((m) => m.AdminIdentities),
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
    path: 'finances',
    loadComponent: () => import('./finances/balances').then((m) => m.AdminBalances),
  },
  {
    path: 'finances/reglements/:id',
    data: { audience: 'admin' },
    loadComponent: () =>
      import('../shared/settlement-sheet/settlement-sheet').then((m) => m.SettlementSheetPage),
  },
  {
    path: 'finances/:ownerId',
    loadComponent: () => import('./finances/owner-settlement').then((m) => m.AdminOwnerSettlement),
  },
  {
    path: 'remboursements',
    loadComponent: () => import('./finances/refunds').then((m) => m.AdminRefunds),
  },
  {
    path: 'tableau-de-bord',
    loadComponent: () => import('./dashboard/dashboard').then((m) => m.AdminDashboard),
  },
  {
    path: 'transactions',
    loadComponent: () => import('./transactions/transactions').then((m) => m.AdminTransactions),
  },
  {
    path: 'commissions',
    loadComponent: () => import('./commissions/commissions').then((m) => m.AdminCommissions),
  },
  {
    path: 'parametres',
    loadComponent: () => import('./settings/settings').then((m) => m.AdminSettings),
  },
  {
    path: 'signalements',
    loadComponent: () => import('./reports/admin-reports').then((m) => m.AdminReports),
  },
  {
    path: 'avis',
    loadComponent: () => import('./reviews/admin-reviews').then((m) => m.AdminReviews),
  },
  {
    path: 'journal',
    loadComponent: () => import('./audit/audit').then((m) => m.AdminAudit),
  },
  {
    path: 'mesure',
    loadComponent: () =>
      import('./tracking/tracking-settings').then((m) => m.AdminTrackingSettings),
  },
  {
    path: 'referencement',
    loadComponent: () => import('./seo/seo').then((m) => m.AdminSeo),
  },
  {
    path: 'pages',
    loadComponent: () => import('./pages/admin-pages').then((m) => m.AdminPages),
  },
  {
    path: 'pages/:id',
    loadComponent: () => import('./pages/admin-page-edit').then((m) => m.AdminPageEdit),
  },
  {
    path: 'modules',
    loadComponent: () => import('./modules/modules').then((m) => m.AdminModules),
  },
];
