/** Un taux saisi en pourcentage (« 12,5 ») en points de base (1250), sans calcul en virgule flottante. */
export function toBasisPoints(input: string): number | null {
  const match = /^(\d{1,3})(?:[.,](\d{1,2}))?$/.exec(input.trim().replace(/\s*%$/, ''));
  if (!match) {
    return null;
  }
  const points = Number(match[1]) * 100 + Number((match[2] ?? '').padEnd(2, '0') || 0);
  return points <= 10_000 ? points : null;
}

/** 1250 devient « 12,5 % ». */
export function toPercent(basisPoints: number): string {
  const units = Math.trunc(basisPoints / 100);
  const rest = String(basisPoints % 100)
    .padStart(2, '0')
    .replace(/0+$/, '');
  return `${units}${rest ? ',' + rest : ''}\u00a0%`;
}
