// Sert le site compilé (rendu serveur) sur le port 4201, avec /api relayé vers l'API des parcours,
// comme le fait Nginx en production. Bien plus léger que « ng serve » sur les exécuteurs de la CI.
import express from 'express';
import { request } from 'node:http';
import { dirname, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const api = new URL(process.env.API_INTERNAL_URL || 'http://localhost:8081');
const { reqHandler } = await import(
  pathToFileURL(resolve(root, 'dist/frontend/server/server.mjs')).href
);

const app = express();
app.use('/api', (req, res) => {
  const upstream = request(
    {
      host: api.hostname,
      port: api.port,
      method: req.method,
      path: `/api${req.url}`,
      headers: { ...req.headers, host: api.host },
    },
    (answer) => {
      res.writeHead(answer.statusCode ?? 502, answer.headers);
      answer.pipe(res);
    },
  );
  upstream.on('error', () => res.status(502).end());
  req.pipe(upstream);
});
app.use(reqHandler);
app.listen(4201, () => console.log('Site des parcours sur http://localhost:4201'));
