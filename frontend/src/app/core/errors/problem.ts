import { HttpErrorResponse } from '@angular/common/http';

/** Code métier d'une erreur `application/problem+json` (cahier des charges 11). */
export function problemCode(error: unknown): string | null {
  if (!(error instanceof HttpErrorResponse)) {
    return null;
  }
  if (error.status === 0) {
    return 'NETWORK';
  }
  let body: unknown = error.error;
  if (typeof body === 'string') {
    try {
      body = JSON.parse(body);
    } catch {
      return null;
    }
  }
  const code = (body as { code?: unknown } | null)?.code;
  return typeof code === 'string' ? code : null;
}
