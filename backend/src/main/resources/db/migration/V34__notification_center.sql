-- Lot 3, étape 3.13 : centre de notifications, préférences et rappels (13.2, F-CLI-55).

-- Une ligne par utilisateur qui a changé ses préférences ; sans ligne, tout est activé.
CREATE TABLE notification_preferences (
    id            uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       uuid        NOT NULL UNIQUE REFERENCES users (id),
    sms_enabled   boolean     NOT NULL DEFAULT true,
    email_enabled boolean     NOT NULL DEFAULT true,
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now(),
    created_by    uuid,
    version       bigint      NOT NULL DEFAULT 0
);

CREATE INDEX ix_notifications_unread ON notifications (user_id) WHERE read_at IS NULL;

-- Chaque rappel n'est envoyé qu'une fois par réservation.
ALTER TABLE reservations
    ADD COLUMN start_reminded_at timestamptz,
    ADD COLUMN end_reminded_at   timestamptz;

ALTER TABLE commissions ADD COLUMN reminded_at timestamptz;

INSERT INTO settings (key, value, type, description) VALUES
    ('notification.reminder_before_start_hours', '24', 'INTEGER', 'Rappel au client N heures avant le début de la location (13.2)'),
    ('notification.reminder_before_end_hours', '2', 'INTEGER', 'Rappel au client N heures avant le retour du véhicule (13.2)'),
    ('finance.cash_debt_reminder_days', '7', 'INTEGER', 'Relance de l''établissement quand une commission espèces reste due N jours (13.2)');
