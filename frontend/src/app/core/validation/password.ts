/** SEC-01 : contrôle d'agrément avant envoi ; le serveur reste seul juge. */
export function isPasswordAcceptable(password: string, minLength: number | null): boolean {
  return password.length >= (minLength ?? 1) && /\p{L}/u.test(password) && /\p{Nd}/u.test(password);
}
