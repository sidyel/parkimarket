-- Lot 1, étape 1.2 : jetons de renouvellement (F-CLI-02, SEC-02) et limite de connexion (SEC-04).

CREATE TABLE refresh_tokens (
    id         uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    -- Tous les jetons issus d'une même connexion : la réutilisation d'un ancien les révoque tous.
    family_id  uuid        NOT NULL,
    token_hash varchar(64) NOT NULL,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint      NOT NULL DEFAULT 0,
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);

CREATE INDEX ix_refresh_tokens_user ON refresh_tokens (user_id) WHERE revoked_at IS NULL;
CREATE INDEX ix_refresh_tokens_family ON refresh_tokens (family_id) WHERE revoked_at IS NULL;

INSERT INTO settings (key, value, type, description) VALUES
    ('security.jwt.access_minutes', '15', 'INTEGER', 'Durée d''un jeton d''accès, en minutes'),
    ('security.jwt.refresh_days', '7', 'INTEGER', 'Durée d''un jeton de renouvellement, en jours'),
    ('security.login.max_attempts', '5', 'INTEGER', 'Tentatives de connexion autorisées par fenêtre et par téléphone'),
    ('security.login.window_minutes', '15', 'INTEGER', 'Fenêtre de limitation des connexions, en minutes');
