/** Contexte de rendu transmis par `server.ts` à l'application Angular. */
export interface VisitorContext {
  /** Chaîne d'adresses du visiteur, au format de l'en-tête `X-Forwarded-For`. */
  forwardedFor?: string;
}

interface IncomingRequest {
  headers: Record<string, string | string[] | undefined>;
  socket: { remoteAddress?: string };
}

/**
 * Adresse du visiteur pour l'API (SEC-04). Derrière Nginx, `X-Forwarded-For` est reprise telle
 * quelle : l'API ne croit que son dernier maillon, celui que le relais a vu lui-même. Sans relais,
 * c'est l'adresse de la connexion.
 */
export function visitorAddress(request: IncomingRequest): string | undefined {
  const header = request.headers['x-forwarded-for'];
  const chain = (Array.isArray(header) ? header.join(', ') : header)?.trim();
  return chain || request.socket.remoteAddress || undefined;
}
