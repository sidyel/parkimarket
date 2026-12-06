import { Routes } from '@angular/router';
import { authGuard, guestGuard } from './core/auth/guards';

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
    path: 'inscription',
    loadComponent: () => import('./public/auth/register/register').then((m) => m.Register),
  },
  {
    path: 'verification',
    loadComponent: () => import('./public/auth/verify/verify').then((m) => m.Verify),
  },
  { path: '**', redirectTo: '' },
];
