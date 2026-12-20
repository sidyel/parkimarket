-- F-PRO-13 : alertes 30 et 7 jours avant l'expiration de l'assurance ou de la visite technique ; une annonce de location
-- est suspendue si l'assurance est expirée.
ALTER TABLE vehicle_documents
    ADD COLUMN first_alert_at   timestamptz,
    ADD COLUMN second_alert_at  timestamptz,
    ADD COLUMN expired_alert_at timestamptz;

ALTER TABLE listings ADD COLUMN suspended_for_insurance boolean NOT NULL DEFAULT false;

INSERT INTO settings (key, value, type, description) VALUES
    ('vehicle.document_alert_first_days', '30', 'INTEGER', 'Première alerte, en jours avant l''expiration d''un document (F-PRO-13)'),
    ('vehicle.document_alert_second_days', '7', 'INTEGER', 'Seconde alerte, en jours avant l''expiration d''un document (F-PRO-13)');
