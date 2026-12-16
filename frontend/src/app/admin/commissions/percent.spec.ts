import { toBasisPoints, toPercent } from './percent';

describe('F-ADM-31 taux en pourcentage', () => {
  it.each([
    ['10', 1000],
    ['12,5', 1250],
    ['12.55', 1255],
    ['0', 0],
    ['0,07', 7],
    ['100', 10_000],
    ['8 %', 800],
  ])('%s donne %i points de base', (input, expected) => {
    expect(toBasisPoints(input)).toBe(expected);
  });

  it.each(['', 'dix', '-5', '100,01', '250', '12,555'])('refuse « %s »', (input) => {
    expect(toBasisPoints(input)).toBeNull();
  });

  it.each([
    [1000, '10\u00a0%'],
    [1250, '12,5\u00a0%'],
    [1255, '12,55\u00a0%'],
    [7, '0,07\u00a0%'],
  ])('%i points de base s’affichent %s', (points, expected) => {
    expect(toPercent(points)).toBe(expected);
  });
});
