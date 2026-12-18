import { TranslateService } from '@ngx-translate/core';
import { errorMessage } from '../core/errors/error-message';
import { problemCode } from '../core/errors/problem';

/** Message lisible d'une erreur de vente : texte propre au code (sales.errors.CODE), sinon le message commun. */
export function saleError(translate: TranslateService, failure: unknown): string {
  const code = problemCode(failure);
  const own = `sales.errors.${code}`;
  return translate.instant(own) !== own ? translate.instant(own) : errorMessage(translate, code);
}
