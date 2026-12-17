/** Enregistre un fichier reçu de l'API (reçu, relevé, justificatif). */
export function saveFile(content: Blob, filename: string): void {
  const url = URL.createObjectURL(content);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.click();
  // Le navigateur lit l'adresse après le clic : la libérer tout de suite annulerait le téléchargement.
  setTimeout(() => URL.revokeObjectURL(url));
}

/** Extension d'après le type annoncé par le serveur. */
export function extensionOf(contentType: string): string {
  return (
    { 'application/pdf': 'pdf', 'image/png': 'png', 'image/jpeg': 'jpg' }[contentType] ?? 'bin'
  );
}
