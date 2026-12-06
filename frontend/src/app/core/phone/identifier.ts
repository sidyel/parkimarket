import { parsePhoneNumberFromString } from 'libphonenumber-js';
import { DEFAULT_COUNTRY } from './countries';

/** Identifiant de connexion : adresse e-mail telle quelle, numéro au format international. */
export function loginIdentifier(input: string): string {
  const value = input.trim();
  if (value.includes('@')) {
    return value;
  }
  const phone = parsePhoneNumberFromString(value, DEFAULT_COUNTRY);
  return phone?.isValid() ? phone.number : value;
}
