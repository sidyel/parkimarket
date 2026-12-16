// Démarre l'API des parcours de bout en bout sur une base neuve (jamais la base de développement).
import { spawn, spawnSync } from 'node:child_process';
import { createWriteStream } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../../..');
const database = 'parkimarket_e2e';

function psql(sql) {
  const result = spawnSync(
    'docker',
    ['compose', 'exec', '-T', 'postgres', 'psql', '-U', 'parkimarket', '-d', 'postgres', '-c', sql],
    { cwd: root, encoding: 'utf8' },
  );
  if (result.status !== 0) {
    console.error(result.stderr || result.stdout);
    throw new Error(`PostgreSQL inaccessible : lancez « docker compose up -d » (${sql})`);
  }
}

psql(`DROP DATABASE IF EXISTS ${database} WITH (FORCE)`);
psql(`CREATE DATABASE ${database}`);

const windows = process.platform === 'win32';
const child = spawn(
  windows ? resolve(root, 'backend', 'mvnw.cmd') : './mvnw',
  ['-q', 'spring-boot:run', '-Dspring-boot.run.profiles=dev'],
  {
    cwd: resolve(root, 'backend'),
    shell: windows,
    stdio: ['inherit', 'pipe', 'inherit'],
    env: {
      ...process.env,
      SERVER_PORT: '8081',
      // Jamais Cloudinary, même si le fichier .env le demande.
      STORAGE_PROVIDER: 'local',
      // Toutes les fenêtres des parcours partagent une adresse : sans ceci, les plus longs
      // atteindraient la limite de requêtes (SEC-04, testée par RequestRateLimitIT).
      APP_RATELIMIT_ENABLED: 'false',
      DB_URL: `jdbc:postgresql://localhost:${process.env.DB_PORT ?? 5432}/${database}`,
      DB_USER: 'parkimarket',
      DB_PASSWORD: 'parkimarket',
      // Valeurs de test : le mot de passe doit être changé à la première connexion.
      ADMIN_PHONE: '+221781234500',
      ADMIN_PASSWORD: 'Initial2026',
      FRONTEND_URL: 'http://localhost:4201',
    },
  },
);
// Recopiée dans un fichier : les parcours y lisent les SMS du faux fournisseur (support/sms.ts).
const log = createWriteStream(join(tmpdir(), 'parkimarket-e2e-backend.log'));
child.stdout.on('data', (chunk) => {
  process.stdout.write(chunk);
  log.write(chunk);
});
child.on('exit', (code) => process.exit(code ?? 0));
for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, () => child.kill());
}
