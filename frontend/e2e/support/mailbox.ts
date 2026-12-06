import { E2E } from '../../playwright.config';

/** Dernier code à six chiffres reçu par une adresse, lu dans Mailpit (le profil dev n'envoie rien dehors). */
export async function lastCodeSentTo(address: string): Promise<string> {
  const deadline = Date.now() + 20_000;
  while (Date.now() < deadline) {
    const search = await fetch(
      `${E2E.mailpit}/api/v1/search?query=${encodeURIComponent(`to:${address}`)}`,
    );
    const { messages } = (await search.json()) as { messages: { ID: string }[] };
    if (messages.length > 0) {
      const detail = await fetch(`${E2E.mailpit}/api/v1/message/${messages[0].ID}`);
      const { Text } = (await detail.json()) as { Text: string };
      const code = /\b(\d{6})\b/.exec(Text)?.[1];
      if (code) {
        return code;
      }
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
  }
  throw new Error(`Aucun code reçu par ${address}`);
}
