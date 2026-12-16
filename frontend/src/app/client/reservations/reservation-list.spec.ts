import { tabOf } from './reservation-list';

describe('F-CLI-25 mes réservations par statut', () => {
  it.each([
    ['EN_ATTENTE_PAIEMENT', 'upcoming'],
    ['EN_ATTENTE_CONFIRMATION', 'upcoming'],
    ['CONFIRMEE', 'upcoming'],
    ['EN_COURS', 'ongoing'],
    ['EN_LITIGE', 'ongoing'],
    ['TERMINEE', 'finished'],
    ['EXPIREE', 'cancelled'],
    ['REFUSEE', 'cancelled'],
    ['ANNULEE_CLIENT', 'cancelled'],
    ['ANNULEE_PARKING', 'cancelled'],
    ['NON_PRESENTE', 'cancelled'],
  ])('%s → %s', (status, tab) => {
    expect(tabOf(status)).toBe(tab);
  });
});
