import { readFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

/** Sortie de l'API des parcours, recopiée par start-backend.mjs. */
const LOG = join(tmpdir(), 'parkimarket-e2e-backend.log');

/** Dernier SMS envoyé à ce numéro et qui correspond : en dev, le faux fournisseur l'écrit dans les logs. */
export async function lastSmsTo(phone: string, matching: RegExp): Promise<string> {
  const marker = `SMS simulé vers ${phone} : `;
  const deadline = Date.now() + 20_000;
  while (Date.now() < deadline) {
    const messages = readFileSync(LOG, 'utf8')
      .split('\n')
      .filter((line) => line.includes(marker))
      .map((line) => line.slice(line.indexOf(marker) + marker.length))
      .filter((text) => matching.test(text));
    if (messages.length > 0) {
      return messages[messages.length - 1];
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
  }
  throw new Error(`Aucun SMS attendu reçu par ${phone}`);
}
