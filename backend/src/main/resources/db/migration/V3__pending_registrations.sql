-- Lot 1, étape 1.1 : l'inscription ne révèle plus si un compte existe (F-CLI-01).
-- Les inscriptions en attente sortent de la table des comptes : users ne contient que des comptes
-- dont le téléphone ou l'adresse a été prouvé.

DELETE FROM otp_codes;
DELETE FROM users WHERE NOT phone_verified AND NOT email_verified;

-- Un code peut désigner une inscription en attente ou un compte.
ALTER TABLE otp_codes DROP CONSTRAINT otp_codes_user_id_fkey;
ALTER TABLE otp_codes RENAME COLUMN user_id TO subject_id;
ALTER INDEX ix_otp_codes_user RENAME TO ix_otp_codes_subject;

CREATE TABLE pending_registrations (
    id            uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    first_name    varchar(80)  NOT NULL,
    last_name     varchar(80)  NOT NULL,
    phone         varchar(16)  NOT NULL,
    email         varchar(254),
    password_hash varchar(100) NOT NULL,
    channel       varchar(10)  NOT NULL,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now(),
    created_by    uuid,
    version       bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_pending_channel CHECK (channel IN ('SMS', 'EMAIL'))
);

CREATE INDEX ix_pending_registrations_phone ON pending_registrations (phone);
CREATE INDEX ix_pending_registrations_created ON pending_registrations (created_at);

-- Une adresse n'appartient à un compte qu'une fois prouvée : une adresse seulement déclarée ne
-- bloque personne et ne sert ni à se connecter ni à recevoir un code.
DROP INDEX uq_users_email;
CREATE UNIQUE INDEX uq_users_verified_email ON users (lower(email)) WHERE email_verified;

INSERT INTO settings (key, value, type, description) VALUES
    ('security.registration.retention_hours', '24', 'INTEGER', 'Conservation d''une inscription jamais validée, en heures');
