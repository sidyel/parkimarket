-- 6.0, 8.5 : une place terminée (véhicule sorti ou période finie sans entrée) sans encaissement confirmé sous 24 h
-- apparaît dans les alertes de l'administrateur. L'heure est enregistrée quand la réservation se termine.
ALTER TABLE spot_bookings ADD COLUMN uncollected_alert_at timestamptz;

CREATE INDEX spot_bookings_uncollected_idx ON spot_bookings (uncollected_alert_at)
    WHERE uncollected_alert_at IS NOT NULL;
