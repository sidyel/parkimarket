import { TestBed } from '@angular/core/testing';
import { Consent } from './consent';

describe('Consentement (15.6)', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({});
  });

  it('attend une réponse du visiteur avant toute balise, puis la garde', () => {
    const consent = TestBed.inject(Consent);
    expect(consent.choice()).toBeNull();
    expect(consent.pending()).toBe(true);
    consent.save({ analytics: true, ads: false });
    expect(consent.pending()).toBe(false);
    expect(JSON.parse(localStorage.getItem('pm.consent')!)).toEqual({
      analytics: true,
      ads: false,
    });
  });

  it('relit le choix enregistré et accepte de tout refuser', () => {
    localStorage.setItem('pm.consent', JSON.stringify({ analytics: true, ads: true }));
    const consent = TestBed.inject(Consent);
    expect(consent.choice()).toEqual({ analytics: true, ads: true });
    consent.refuseAll();
    expect(consent.choice()).toEqual({ analytics: false, ads: false });
  });
});
