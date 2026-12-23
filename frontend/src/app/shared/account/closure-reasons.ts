/** F-CLI-06 : motifs de refus renvoyés par le serveur, dans l'ordre où on les montre. */
export const CLOSURE_REASONS = [
  'OPEN_RENTAL',
  'OPEN_PURCHASE',
  'OPEN_SPOT',
  'OPEN_SPOT_SUBSCRIPTION',
  'OPEN_DISPUTE',
  'MONEY_OWED_TO_YOU',
  'MONEY_OWED_BY_YOU',
  'ESTABLISHMENT_OPEN',
  'LAST_SUPER_ADMIN',
] as const;
