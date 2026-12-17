import { addDays, mondayOf, touches } from './planning-days';

describe('F-PRO-30 jours du planning', () => {
  it('passe les fins de mois et d’année', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01');
    expect(addDays('2027-03-01', -1)).toBe('2027-02-28');
  });

  it.each([
    ['2026-12-14', '2026-12-14'],
    ['2026-12-16', '2026-12-14'],
    ['2026-12-20', '2026-12-14'],
    ['2026-12-21', '2026-12-21'],
  ])('le lundi de la semaine du %s est le %s', (day, monday) => {
    expect(mondayOf(day)).toBe(monday);
  });

  it.each([
    ['2026-12-15', false],
    ['2026-12-16', true],
    ['2026-12-17', true],
    ['2026-12-18', true],
    ['2026-12-19', false],
  ])('une location du 16 à 8 h au 18 à 8 h touche le %s : %s', (day, expected) => {
    expect(touches('2026-12-16T08:00:00Z', '2026-12-18T08:00:00Z', day)).toBe(expected);
  });

  it('une location rendue à minuit ne touche pas le jour qui commence', () => {
    expect(touches('2026-12-16T08:00:00Z', '2026-12-18T00:00:00Z', '2026-12-18')).toBe(false);
  });
});
