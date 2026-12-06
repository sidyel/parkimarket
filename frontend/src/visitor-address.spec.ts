import { visitorAddress } from './visitor-address';

describe('Adresse du visiteur transmise à l’API (SEC-04)', () => {
  const socket = { remoteAddress: '172.18.0.5' };

  it('reprend la chaîne X-Forwarded-For du relais', () => {
    expect(visitorAddress({ headers: { 'x-forwarded-for': '203.0.113.7' }, socket })).toBe(
      '203.0.113.7',
    );
    expect(
      visitorAddress({ headers: { 'x-forwarded-for': ['198.51.100.1', '203.0.113.7'] }, socket }),
    ).toBe('198.51.100.1, 203.0.113.7');
  });

  it('se rabat sur l’adresse de la connexion', () => {
    expect(visitorAddress({ headers: {}, socket })).toBe('172.18.0.5');
    expect(visitorAddress({ headers: { 'x-forwarded-for': ' ' }, socket })).toBe('172.18.0.5');
  });

  it('ne renvoie rien quand aucune adresse n’est connue', () => {
    expect(visitorAddress({ headers: {}, socket: {} })).toBeUndefined();
  });
});
