/** Jours au format AAAA-MM-JJ. Dakar est en UTC toute l'année : le calcul se fait en UTC (RG-02). */

export function addDays(day: string, count: number): string {
  const date = new Date(`${day}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + count);
  return date.toISOString().slice(0, 10);
}

/** Le lundi de la semaine de ce jour. */
export function mondayOf(day: string): string {
  const weekday = new Date(`${day}T00:00:00Z`).getUTCDay();
  return addDays(day, -((weekday + 6) % 7));
}

/** La période [start, end[ touche-t-elle ce jour ? Une fin à minuit pile ne touche pas le jour qui commence. */
export function touches(start: string, end: string, day: string): boolean {
  const from = Date.parse(`${day}T00:00:00Z`);
  return Date.parse(start) < from + 86_400_000 && Date.parse(end) > from;
}
