import { Observable } from 'rxjs';

/**
 * Ouvre dans un nouvel onglet un document protégé, reçu de l'API avec le jeton : il n'a pas
 * d'adresse à ouvrir directement.
 */
export function openBlob(content: Observable<Blob>, fail: (error: unknown) => void): void {
  // Ouverte pendant le clic, sinon le navigateur bloque la nouvelle fenêtre.
  const tab = window.open('', '_blank');
  content.subscribe({
    next: (blob) => {
      const url = URL.createObjectURL(blob);
      if (tab) {
        tab.location.href = url;
      } else {
        window.location.assign(url);
      }
      setTimeout(() => URL.revokeObjectURL(url), 60_000);
    },
    error: (error: unknown) => {
      tab?.close();
      fail(error);
    },
  });
}
