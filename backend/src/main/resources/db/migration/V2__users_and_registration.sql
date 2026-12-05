-- Lot 1, étape 1.1 : comptes, rôles et codes à usage unique (F-CLI-01, cahier des charges 10.1).

CREATE TABLE users (
    id                   uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    first_name           varchar(80)  NOT NULL,
    last_name            varchar(80)  NOT NULL,
    phone                varchar(16)  NOT NULL,
    email                varchar(254),
    password_hash        varchar(100) NOT NULL,
    avatar_url           varchar(500),
    address              varchar(255),
    city                 varchar(100),
    birth_date           date,
    locale               varchar(10)  NOT NULL DEFAULT 'fr',
    status               varchar(20)  NOT NULL DEFAULT 'ACTIF',
    phone_verified       boolean      NOT NULL DEFAULT false,
    email_verified       boolean      NOT NULL DEFAULT false,
    identity_verified    boolean      NOT NULL DEFAULT false,
    no_show_count        integer      NOT NULL DEFAULT 0,
    must_change_password boolean      NOT NULL DEFAULT false,
    deleted_at           timestamptz,
    created_at           timestamptz  NOT NULL DEFAULT now(),
    updated_at           timestamptz  NOT NULL DEFAULT now(),
    created_by           uuid,
    version              bigint       NOT NULL DEFAULT 0,
    -- RG-03 : numéro unique sur toute la plateforme, au format E.164.
    CONSTRAINT uq_users_phone UNIQUE (phone),
    CONSTRAINT ck_users_phone_e164 CHECK (phone ~ '^\+[1-9][0-9]{6,14}$'),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIF', 'SUSPENDU', 'SUPPRIME'))
);

CREATE UNIQUE INDEX uq_users_email ON users (lower(email)) WHERE email IS NOT NULL;

CREATE TABLE user_roles (
    id         uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role       varchar(20) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint      NOT NULL DEFAULT 0,
    CONSTRAINT uq_user_roles UNIQUE (user_id, role),
    CONSTRAINT ck_user_roles_role CHECK (role IN ('CLIENT', 'OWNER', 'MANAGER', 'ADMIN', 'SUPER_ADMIN'))
);

CREATE TABLE otp_codes (
    id          uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    -- Conservé si l'inscription non validée est remplacée, pour que la limite d'envois tienne (SEC-04).
    user_id     uuid         REFERENCES users (id) ON DELETE SET NULL,
    target      varchar(254) NOT NULL,
    channel     varchar(10)  NOT NULL,
    purpose     varchar(30)  NOT NULL,
    code_hash   varchar(100) NOT NULL,
    expires_at  timestamptz  NOT NULL,
    attempts    integer      NOT NULL DEFAULT 0,
    consumed_at timestamptz,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now(),
    created_by  uuid,
    version     bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_otp_channel CHECK (channel IN ('SMS', 'EMAIL')),
    CONSTRAINT ck_otp_purpose CHECK (purpose IN ('INSCRIPTION', 'MOT_DE_PASSE', 'SIGNATURE'))
);

CREATE INDEX ix_otp_codes_user ON otp_codes (user_id, purpose, created_at);
CREATE INDEX ix_otp_codes_target ON otp_codes (target, created_at);

-- Valeurs de départ (SEC-01, SEC-04, SEC-05), modifiables par l'administrateur.
INSERT INTO settings (key, value, type, description) VALUES
    ('security.password.min_length', '8', 'INTEGER', 'Longueur minimale du mot de passe'),
    ('security.otp.length', '6', 'INTEGER', 'Nombre de chiffres du code à usage unique'),
    ('security.otp.validity_minutes', '10', 'INTEGER', 'Durée de validité d''un code, en minutes'),
    ('security.otp.max_attempts', '5', 'INTEGER', 'Essais autorisés par code'),
    ('security.otp.max_sends_per_hour', '3', 'INTEGER', 'Envois de code par heure et par destinataire'),
    ('sms.allowed_countries', '["SN"]', 'JSON', 'Pays (ISO 3166-1) vers lesquels les SMS sont envoyés');
