import { ApplicationConfig, mergeApplicationConfig } from '@angular/core';
import { provideServerRendering, withRoutes } from '@angular/ssr';
import { provideApi } from './api';
import { appConfig } from './app.config';
import { serverRoutes } from './app.routes.server';

const serverConfig: ApplicationConfig = {
  providers: [
    provideServerRendering(withRoutes(serverRoutes)),
    // Au rendu serveur, l'API est appelée directement (adresse interne en Docker).
    provideApi(process.env['API_INTERNAL_URL'] || 'http://localhost:8080'),
  ],
};

export const config = mergeApplicationConfig(appConfig, serverConfig);
