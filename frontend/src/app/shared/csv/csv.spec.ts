import { toCsv } from './csv';

describe('Export CSV (F-PRO-61)', () => {
  it('sépare par des points-virgules, commence par le BOM et protège les guillemets', () => {
    const csv = toCsv(
      ['Référence', 'Montant'],
      [
        ['R-1', 75000],
        ['À "voir"; vite', 0],
      ],
    );
    expect(csv.startsWith('﻿Référence;Montant\r\n')).toBe(true);
    expect(csv).toContain('R-1;75000\r\n');
    expect(csv).toContain('"À ""voir""; vite";0\r\n');
  });

  it('neutralise une valeur qui serait lue comme une formule, sans toucher aux nombres', () => {
    expect(toCsv(['a', 'b'], [['=1+1', -5]])).toContain("'=1+1;-5");
  });
});
