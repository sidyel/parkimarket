import { Routes, UrlSegment } from '@angular/router';
import { authGuard, guestGuard, roleGuard } from './core/auth/guards';

/** Adresses de recherche lisibles (SEO-02) : type d'offre, puis ville et quartier. */
function searchRoutes(base: string, type: 'LOCATION' | 'VENTE', category?: string): Routes {
  return ['', '/:ville', '/:ville/:quartier'].map((place) => ({
    path: base + place,
    loadComponent: () => import('./public/search/search').then((m) => m.Search),
    data: { type, base, category },
  }));
}

/**
 * SEO-02 : `/location-{catégorie}/{ville}` (location-4x4/saint-louis, location-minibus/dakar…). `location-voiture` est
 * la page de toutes les catégories ; une catégorie inconnue répond 404 (voir la page de recherche).
 */
function categorySearchRoutes(): Routes {
  return ['', '/:ville', '/:ville/:quartier'].map((place) => ({
    matcher: (segments: UrlSegment[]) => {
      const wanted = place === '' ? 1 : place === '/:ville' ? 2 : 3;
      const first = segments[0]?.path ?? '';
      const slug = /^location-(.+)$/.exec(first)?.[1];
      if (!slug || slug === 'voiture' || segments.length !== wanted) {
        return null;
      }
      const posParams: Record<string, UrlSegment> = {};
      if (wanted > 1) {
        posParams['ville'] = segments[1];
      }
      if (wanted > 2) {
        posParams['quartier'] = segments[2];
      }
      return { consumed: segments, posParams };
    },
    loadComponent: () => import('./public/search/search').then((m) => m.Search),
    data: { type: 'LOCATION', base: 'location-:categorie' },
  }));
}

export const routes: Routes = [
  { path: '', loadComponent: () => import('./public/home/home').then((m) => m.Home) },
  { path: 'carte', loadComponent: () => import('./public/map/map-page').then((m) => m.MapPage) },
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
    path: 'reserver/:code',
    canActivate: [authGuard],
    loadComponent: () => import('./client/booking/booking').then((m) => m.Booking),
  },
  {
    path: 'mes-alertes',
    canActivate: [authGuard],
    loadComponent: () => import('./client/alerts/my-alerts').then((m) => m.MyAlerts),
  },
  {
    path: 'alertes/arreter/:token',
    loadComponent: () => import('./client/alerts/stop-alert').then((m) => m.StopAlert),
  },
  {
    path: 'comparateur',
    loadComponent: () => import('./public/compare/compare-page').then((m) => m.ComparePage),
  },
  {
    path: 'mes-favoris',
    canActivate: [authGuard],
    loadComponent: () => import('./client/favorites/my-favorites').then((m) => m.MyFavorites),
  },
  {
    path: 'acheter/:code',
    canActivate: [authGuard],
    loadComponent: () => import('./client/purchases/buy').then((m) => m.Buy),
  },
  {
    path: 'mes-achats',
    canActivate: [authGuard],
    loadComponent: () => import('./client/purchases/my-purchases').then((m) => m.MyPurchases),
  },
  {
    path: 'mes-notifications',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./client/notifications/notification-center').then((m) => m.NotificationCenterPage),
  },
  {
    path: 'mes-messages',
    canActivate: [authGuard],
    loadComponent: () => import('./client/messages/client-messages').then((m) => m.ClientMessages),
  },
  {
    path: 'mes-messages/nouveau',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./client/messages/new-conversation').then((m) => m.NewConversation),
  },
  {
    path: 'mes-messages/:id',
    canActivate: [authGuard],
    loadComponent: () => import('./client/messages/client-messages').then((m) => m.ClientMessages),
  },
  {
    path: 'place-parking',
    loadComponent: () => import('./public/spots/spot-search').then((m) => m.SpotSearch),
  },
  {
    path: 'mes-places',
    canActivate: [authGuard],
    loadComponent: () => import('./client/spots/my-spots').then((m) => m.MySpots),
  },
  {
    path: 'mes-reservations',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./client/reservations/reservation-list').then((m) => m.ReservationList),
  },
  {
    path: 'mes-reservations/:id',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./client/reservations/reservation-detail').then((m) => m.ReservationDetail),
  },
  {
    path: 'mock-paiement/:reference',
    canActivate: [authGuard],
    loadComponent: () => import('./client/mock-payment/mock-payment').then((m) => m.MockPayment),
  },
  {
    path: 'mes-paiements',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./client/payments/payment-history').then((m) => m.PaymentHistoryPage),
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
    loadChildren: () => import('./owner/owner.routes').then((m) => m.ownerRoutes),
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
    loadChildren: () => import('./admin/admin.routes').then((m) => m.adminRoutes),
  },
  {
    path: 'inscription',
    loadComponent: () => import('./public/auth/register/register').then((m) => m.Register),
  },
  {
    path: 'verification',
    loadComponent: () => import('./public/auth/verify/verify').then((m) => m.Verify),
  },
  {
    path: 'vehicule/:slug',
    loadComponent: () => import('./public/listing/listing-page').then((m) => m.ListingPage),
  },
  {
    path: 'etablissement/:slug',
    loadComponent: () => import('./public/parking/parking-page').then((m) => m.ParkingPage),
  },
  ...searchRoutes('location-voiture', 'LOCATION'),
  // SEO-02 : anciennes adresses de l'étape 6.4, redirigées en 301.
  {
    path: 'location/:categorie/:ville',
    loadComponent: () => import('./public/redirect/moved-landing').then((m) => m.MovedLanding),
    data: { type: 'location' },
  },
  {
    path: 'vente/:categorie/:ville',
    loadComponent: () => import('./public/redirect/moved-landing').then((m) => m.MovedLanding),
    data: { type: 'vente' },
  },
  ...searchRoutes('voiture-a-vendre', 'VENTE'),
  ...categorySearchRoutes(),
  // F-ADM-51, SEO-21 : pages de contenu et guides.
  ...['cgu', 'cgv', 'confidentialite', 'faq', 'a-propos', 'contact'].map((slug) => ({
    path: slug,
    loadComponent: () => import('./public/content/content-page').then((m) => m.ContentPage),
    data: { slug },
  })),
  {
    path: 'guides',
    loadComponent: () => import('./public/content/guides').then((m) => m.Guides),
  },
  {
    path: 'guides/:slug',
    loadComponent: () => import('./public/content/content-page').then((m) => m.ContentPage),
  },
  { path: '**', redirectTo: '' },
];
