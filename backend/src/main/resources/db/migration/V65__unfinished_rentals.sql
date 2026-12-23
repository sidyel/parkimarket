-- 5.15 : une location restée CONFIRMEE après sa fin prévue donne une seule alerte « À traiter ».
ALTER TABLE reservations ADD COLUMN unfinished_alerted_at timestamptz;

CREATE INDEX reservations_unfinished_idx ON reservations (end_at)
    WHERE status = 'CONFIRMEE' AND unfinished_alerted_at IS NULL;

INSERT INTO settings (key, value, type, description) VALUES
    ('rental.unfinished_alert_hours', '24', 'INTEGER', 'Heures après la fin prévue d''une location restée confirmée (ni remise ni absence) avant l''alerte à traiter (9.6)');
