-- Lot 1, étape 1.4 : profil (F-CLI-04), changement d'adresse e-mail et photo (SEC-06).

-- Nouvelle adresse demandée, appliquée seulement une fois prouvée par un code. Une demande par compte.
CREATE TABLE email_changes (
    id         uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    new_email  varchar(254) NOT NULL,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT uq_email_changes_user UNIQUE (user_id)
);

ALTER TABLE otp_codes DROP CONSTRAINT ck_otp_purpose;
ALTER TABLE otp_codes ADD CONSTRAINT ck_otp_purpose
    CHECK (purpose IN ('INSCRIPTION', 'MOT_DE_PASSE', 'CHANGEMENT_EMAIL', 'SIGNATURE'));

INSERT INTO settings (key, value, type, description) VALUES
    ('profile.locales', '["fr"]', 'JSON', 'Langues proposées comme langue préférée'),
    ('files.photo.max_bytes', '5242880', 'INTEGER', 'Taille maximale d''une photo, en octets'),
    ('files.photo.max_pixels', '40000000', 'INTEGER', 'Nombre maximal de pixels d''une photo avant décodage'),
    ('files.avatar.max_side', '800', 'INTEGER', 'Plus grand côté d''une photo de profil conservée, en pixels');
