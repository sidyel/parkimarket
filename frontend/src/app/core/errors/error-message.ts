import { TranslateService } from '@ngx-translate/core';

/** Phrase de `fr.json` pour un code d'erreur ; message général si le code est inconnu (ENF-09). */
export function errorMessage(translate: TranslateService, code: string | null): string {
  const key = `errors.${code}`;
  const message: string = translate.instant(key);
  return code && message !== key ? message : translate.instant('errors.generic');
}
