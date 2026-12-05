import { TranslateLoader, TranslationObject } from '@ngx-translate/core';
import { Observable, of } from 'rxjs';
import fr from '../../../assets/i18n/fr.json';

/**
 * Textes français inclus dans le paquet : disponibles immédiatement au rendu serveur (ENF-07), sans
 * requête supplémentaire en 3G.
 */
export class StaticTranslateLoader implements TranslateLoader {
  getTranslation(): Observable<TranslationObject> {
    return of(fr);
  }
}
