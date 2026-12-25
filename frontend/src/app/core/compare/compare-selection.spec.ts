import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { CompareSelection } from './compare-selection';

const LIMIT = 'http://localhost:8080/api/v1/public/listings/compare/limit';
const car = (id: string, type = 'LOCATION') => ({ id, type, title: `Voiture ${id}` });

function start(max = 3, stored?: unknown) {
  localStorage.clear();
  if (stored) {
    localStorage.setItem('pm.compare', JSON.stringify(stored));
  }
  TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  const selection = TestBed.inject(CompareSelection);
  TestBed.inject(HttpTestingController).expectOne(LIMIT).flush({ max });
  return selection;
}

/** F-CLI-18 : la sélection des véhicules à comparer. */
describe('CompareSelection', () => {
  afterEach(() => localStorage.clear());

  it('garde jusqu’au nombre maximal du serveur, pas un de plus', () => {
    const selection = start(3);
    expect(selection.toggle(car('a'))).toBe('added');
    expect(selection.toggle(car('b'))).toBe('added');
    expect(selection.toggle(car('c'))).toBe('added');
    expect(selection.toggle(car('d'))).toBe('full');
    expect(selection.count()).toBe(3);
    expect(selection.notice()).toBe('full');
  });

  it('le plafond suit le réglage du serveur', () => {
    const selection = start(2);
    selection.toggle(car('a'));
    selection.toggle(car('b'));
    expect(selection.toggle(car('c'))).toBe('full');
  });

  it('refuse de mélanger une location et une vente', () => {
    const selection = start(3);
    selection.toggle(car('a', 'LOCATION'));
    expect(selection.toggle(car('b', 'VENTE'))).toBe('type');
    expect(selection.items().map((item) => item.id)).toEqual(['a']);
    expect(selection.notice()).toBe('type');
  });

  it('un second clic retire le véhicule, et la sélection survit à un rechargement', () => {
    const selection = start(3);
    selection.toggle(car('a'));
    selection.toggle(car('b'));
    expect(selection.toggle(car('a'))).toBe('removed');
    expect(JSON.parse(localStorage.getItem('pm.compare') ?? '[]')).toEqual([car('b')]);
  });

  it('ne conserve que l’identifiant, l’offre et le titre (rien de personnel)', () => {
    const selection = start(3);
    selection.toggle({ ...car('a'), phone: '+221770000000' } as never);
    const stored = JSON.parse(localStorage.getItem('pm.compare') ?? '[]');
    expect(Object.keys(stored[0]).sort()).toEqual(['id', 'title', 'type']);
  });

  it('relit la sélection du navigateur et ignore ce qui est abîmé', () => {
    const selection = start(3, [car('a'), { id: 5 }, 'x']);
    expect(selection.items().map((item) => item.id)).toEqual(['a']);
  });

  it('un plafond réduit entre deux visites garde les premiers choisis', () => {
    const selection = start(2, [car('a'), car('b'), car('c')]);
    expect(selection.items().map((item) => item.id)).toEqual(['a', 'b']);
  });
});
