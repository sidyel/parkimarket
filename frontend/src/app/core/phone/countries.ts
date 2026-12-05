import { CountryCode, getCountries, getCountryCallingCode } from 'libphonenumber-js';

export interface PhoneCountry {
  readonly code: CountryCode;
  readonly dial: string;
  readonly name: string;
}

export const DEFAULT_COUNTRY: CountryCode = 'SN';

/** Pays proposés dans le formulaire : le Sénégal d'abord, puis l'ordre alphabétique. */
export function phoneCountries(locale = 'fr'): PhoneCountry[] {
  const names = new Intl.DisplayNames([locale], { type: 'region' });
  return getCountries()
    .map((code) => ({
      code,
      dial: `+${getCountryCallingCode(code)}`,
      name: names.of(code) ?? code,
    }))
    .sort(
      (a, b) =>
        Number(b.code === DEFAULT_COUNTRY) - Number(a.code === DEFAULT_COUNTRY) ||
        a.name.localeCompare(b.name, locale),
    );
}
