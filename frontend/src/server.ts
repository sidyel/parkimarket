import {
  AngularNodeAppEngine,
  createNodeRequestHandler,
  isMainModule,
  writeResponseToNodeResponse,
} from '@angular/ssr/node';
import express from 'express';
import { join } from 'node:path';
import { VisitorContext, visitorAddress } from './visitor-address';

const browserDistFolder = join(import.meta.dirname, '../browser');

const app = express();
// Ne pas annoncer la technologie du serveur (SEC-08).
app.disable('x-powered-by');
const angularApp = new AngularNodeAppEngine();

/**
 * Serve static files from /browser
 */
app.use(
  express.static(browserDistFolder, {
    maxAge: '1y',
    index: false,
    redirect: false,
  }),
);

/** SEO-05 : plan du site et robots.txt viennent de l'API, servis à la racine ; MKT-12 : le flux catalogue de Meta aussi. */
const apiInternal = process.env['API_INTERNAL_URL'] || 'http://localhost:8080';
for (const file of ['sitemap.xml', 'robots.txt', 'feeds/meta-vehicles.xml']) {
  app.get(`/${file}`, (_req, res, next) => {
    fetch(`${apiInternal}/api/v1/public/${file}`)
      .then(async (upstream) => {
        res
          .status(upstream.status)
          .type(upstream.headers.get('content-type') ?? 'text/plain')
          .set('Cache-Control', 'public, max-age=3600')
          .send(await upstream.text());
      })
      .catch(next);
  });
}

/**
 * Handle all other requests by rendering the Angular application.
 */
app.use((req, res, next) => {
  angularApp
    // L'API limite les requêtes par adresse : elle doit connaître celle du visiteur (SEC-04).
    .handle(req, { forwardedFor: visitorAddress(req) } satisfies VisitorContext)
    .then((response) => (response ? writeResponseToNodeResponse(response, res) : next()))
    .catch(next);
});

/**
 * Start the server if this module is the main entry point, or it is ran via PM2.
 * The server listens on the port defined by the `PORT` environment variable, or defaults to 4000.
 */
if (isMainModule(import.meta.url) || process.env['pm_id']) {
  const port = process.env['PORT'] || 4000;
  app.listen(port, (error) => {
    if (error) {
      throw error;
    }

    console.log(`Node Express server listening on http://localhost:${port}`);
  });
}

/**
 * Request handler used by the Angular CLI (for dev-server and during build) or Firebase Cloud Functions.
 */
export const reqHandler = createNodeRequestHandler(app);
