import { fcfa } from './fcfa.pipe';

describe('Montants (UX-10, RG-01)', () => {
  it('sépare les milliers par des espaces insécables', () => {
    expect(fcfa(165000)).toBe('165\u00a0000\u00a0FCFA');
    expect(fcfa(900)).toBe('900\u00a0FCFA');
    expect(fcfa(12500000)).toBe('12\u00a0500\u00a0000\u00a0FCFA');
  });
});
