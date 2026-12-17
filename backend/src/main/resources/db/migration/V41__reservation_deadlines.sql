-- Chaque compte à rebours enregistre son heure limite sur la réservation quand il démarre (RG-18, 8.4, 8.5, 8.7).
-- Les tâches planifiées lisent ces heures ; un changement de réglage ne vaut que pour la suite.
-- L'heure de réponse de l'établissement existe déjà : reservations.confirmation_deadline.
ALTER TABLE reservations
    ADD COLUMN no_show_at                   timestamptz,
    ADD COLUMN client_confirmation_deadline timestamptz,
    ADD COLUMN auto_release_at              timestamptz,
    ADD COLUMN first_release_at             timestamptz,
    ADD COLUMN first_release_percent        integer CHECK (first_release_percent BETWEEN 0 AND 100),
    ADD COLUMN uncollected_alert_at         timestamptz;

CREATE INDEX ix_reservations_client_confirmation ON reservations (client_confirmation_deadline)
    WHERE client_confirmation_deadline IS NOT NULL;
CREATE INDEX ix_reservations_auto_release ON reservations (auto_release_at) WHERE status = 'EN_COURS';
CREATE INDEX ix_reservations_first_release ON reservations (first_release_at) WHERE first_release_at IS NOT NULL;
CREATE INDEX ix_reservations_uncollected ON reservations (uncollected_alert_at) WHERE uncollected_alert_at IS NOT NULL;

INSERT INTO settings (key, value, type, description) VALUES
    ('payment.uncollected_alert_hours', '24', 'INTEGER', 'Alerte administrateur si une location terminée n''a pas d''encaissement confirmé N heures après sa fin (8.5)');

-- reprise : les réservations existantes reçoivent l'heure calculée avec le réglage en vigueur.
UPDATE reservations
SET confirmation_deadline = least(
    now() + make_interval(hours => (SELECT value::int FROM settings WHERE key = 'rental.confirmation_hours')), start_at)
WHERE status = 'EN_ATTENTE_CONFIRMATION' AND confirmation_deadline IS NULL;

UPDATE reservations
SET no_show_at = start_at + make_interval(mins => (SELECT value::int FROM settings WHERE key = 'rental.no_show_delay_minutes'))
WHERE status = 'CONFIRMEE' AND no_show_at IS NULL;

UPDATE reservations r
SET client_confirmation_deadline = p.received_at
    + make_interval(hours => (SELECT value::int FROM settings WHERE key = 'payment.client_confirmation_hours'))
FROM payments p
WHERE p.transaction_type = 'LOCATION' AND p.transaction_id = r.id
  AND p.status = 'ENCAISSE' AND p.client_confirmed IS NULL AND p.received_at IS NOT NULL
  AND r.client_confirmation_deadline IS NULL;

UPDATE reservations
SET auto_release_at = end_at + make_interval(hours => (SELECT value::int FROM settings WHERE key = 'payment.auto_release_hours'))
WHERE status = 'EN_COURS' AND auto_release_at IS NULL;

UPDATE reservations r
SET first_release_at = r.handed_over_at
        + make_interval(hours => (SELECT value::int FROM settings WHERE key = 'payment.long_rental_first_release_hours')),
    first_release_percent = (SELECT value::int FROM settings WHERE key = 'payment.long_rental_first_release_percent')
WHERE r.status = 'EN_COURS' AND r.handed_over_at IS NOT NULL AND r.first_release_at IS NULL
  AND r.days > (SELECT value::int FROM settings WHERE key = 'payment.long_rental_days')
  AND NOT EXISTS (SELECT 1 FROM payouts o WHERE o.transaction_id = r.id);

UPDATE reservations r
SET uncollected_alert_at = coalesce(r.returned_at, r.updated_at)
    + make_interval(hours => (SELECT value::int FROM settings WHERE key = 'payment.uncollected_alert_hours'))
WHERE r.status = 'TERMINEE' AND r.uncollected_alert_at IS NULL
  AND EXISTS (SELECT 1 FROM payments p
              WHERE p.transaction_type = 'LOCATION' AND p.transaction_id = r.id AND p.status = 'EN_ATTENTE_ESPECES');
