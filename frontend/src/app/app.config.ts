import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import { provideClientHydration, withEventReplay } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';

import { provideApi } from './api';
import { routes } from './app.routes';
import { authInterceptor } from './core/auth/auth.interceptor';
import { forwardVisitorAddress } from './core/http/forward-visitor-address';
import { provideI18n } from './core/i18n/provide-i18n';
import { provideTheme } from './core/theme/provide-theme';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    provideClientHydration(withEventReplay()),
    provideHttpClient(withFetch(), withInterceptors([forwardVisitorAddress, authInterceptor])),
    // Chemins relatifs : proxy de dev ou Nginx.
    provideApi(''),
    provideI18n(),
    provideTheme(),
  ],
};
