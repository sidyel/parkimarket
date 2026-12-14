-- Lot 2, étape 2.4 : validation des établissements (F-ADM-11, F-ADM-13) et notifications (13.2).
ALTER TABLE parkings
    ADD COLUMN status_reason      varchar(500),
    ADD COLUMN submitted_at       timestamptz NOT NULL DEFAULT now(),
    ADD COLUMN reviewed_at        timestamptz,
    ADD COLUMN reviewed_by        uuid REFERENCES users (id),
    ADD COLUMN dossier_changed_at timestamptz;

CREATE TABLE notifications (
    id         uuid          PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type       varchar(50)   NOT NULL,
    title      varchar(200)  NOT NULL,
    body       varchar(1000) NOT NULL,
    link       varchar(300),
    channels   varchar(50)   NOT NULL,
    read_at    timestamptz,
    created_at timestamptz   NOT NULL DEFAULT now(),
    updated_at timestamptz   NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint        NOT NULL DEFAULT 0
);
CREATE INDEX ix_notifications_user ON notifications (user_id, created_at DESC);
