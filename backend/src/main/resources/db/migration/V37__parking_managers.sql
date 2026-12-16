-- F-PRO-04 : gestionnaires d'un établissement. Sans user_id, la ligne est une invitation : elle ne s'attache qu'au
-- compte qui prouve ce numéro par SMS.
CREATE TABLE parking_managers (
    id                    uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    parking_id            uuid        NOT NULL REFERENCES parkings (id) ON DELETE CASCADE,
    phone                 varchar(24) NOT NULL,
    user_id               uuid        REFERENCES users (id) ON DELETE CASCADE,
    active                boolean     NOT NULL DEFAULT true,
    invitation_expires_at timestamptz NOT NULL,
    created_at            timestamptz NOT NULL DEFAULT now(),
    updated_at            timestamptz NOT NULL DEFAULT now(),
    created_by            uuid,
    version               bigint      NOT NULL DEFAULT 0,
    CONSTRAINT uq_parking_managers_phone UNIQUE (parking_id, phone)
);
CREATE INDEX idx_parking_managers_user ON parking_managers (user_id) WHERE active;
CREATE INDEX idx_parking_managers_pending ON parking_managers (phone) WHERE user_id IS NULL AND active;

-- SEC-04 : envois d'invitations par propriétaire, pour le plafond journalier. Retirer puis réinviter compte.
CREATE TABLE parking_manager_invitation_sends (
    id       uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    sent_at  timestamptz NOT NULL
);
CREATE INDEX idx_manager_invitation_sends ON parking_manager_invitation_sends (owner_id, sent_at);

INSERT INTO settings (key, value, type, description) VALUES
    ('managers.invitation_days', '30', 'INTEGER', 'Durée de validité d''une invitation de gestionnaire, en jours (F-PRO-04)'),
    ('managers.max_invitations_per_day', '10', 'INTEGER', 'Invitations de gestionnaire par propriétaire et par 24 h (F-PRO-04, SEC-04)');
