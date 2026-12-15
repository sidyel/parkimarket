/** Plus grand côté envoyé : le serveur contrôle et réduit de toute façon (SEC-06). */
const MAX_SIDE = 2000;

/**
 * ENF-03 : réduit une photo avant l'envoi et convertit le WebP en JPEG. Sans les outils du navigateur,
 * ou si l'image est illisible, le fichier part tel quel et le serveur tranche.
 */
export async function reduceImage(file: File, maxSide = MAX_SIDE): Promise<File> {
  if (typeof createImageBitmap !== 'function') {
    return file;
  }
  try {
    const bitmap = await createImageBitmap(file);
    const scale = Math.min(1, maxSide / Math.max(bitmap.width, bitmap.height));
    if (scale === 1 && file.type !== 'image/webp') {
      bitmap.close();
      return file;
    }
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(bitmap.width * scale);
    canvas.height = Math.round(bitmap.height * scale);
    canvas.getContext('2d')!.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
    bitmap.close();
    const blob = await new Promise<Blob | null>((resolve) =>
      canvas.toBlob(resolve, 'image/jpeg', 0.85),
    );
    return blob
      ? new File([blob], file.name.replace(/\.\w+$/, '') + '.jpg', { type: 'image/jpeg' })
      : file;
  } catch {
    return file;
  }
}
