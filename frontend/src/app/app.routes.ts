import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', loadComponent: () => import('./public/home/home').then((m) => m.Home) },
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
