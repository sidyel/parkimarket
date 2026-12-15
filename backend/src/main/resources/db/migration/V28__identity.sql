-- Lot 3, étape 3.4 : identité du client (F-CLI-05, F-ADM-12, RG-14, SEC-10).

COMMENT ON FUNCTION reservation_period(timestamptz, timestamptz, integer) IS
    'Période bloquée par une réservation : du début à la fin plus la marge, en minutes. N''ajoute que des minutes '
    '(jamais de jours ni de mois), donc indépendante du fuseau : déclarée IMMUTABLE pour la colonne générée '
    'reservations.period. Ne jamais la modifier : une colonne générée stockée n''est pas recalculée pour les lignes '
    'existantes, et le calendrier des réservations déjà prises changerait en silence. Changer la règle = nouvelle '
    'fonction et nouvelle colonne.';

-- RG-14 : date d'obtention du permis, demandée dans le parcours de réservation (la date de naissance existe déjà).
ALTER TABLE users ADD COLUMN license_date date;

CREATE TABLE identity_documents (
    id                    uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id               uuid         NOT NULL REFERENCES users (id),
    type                  varchar(10)  NOT NULL CHECK (type IN ('CNI', 'PASSEPORT', 'PERMIS')),
    -- Jamais écrit dans les logs ni le journal d'audit (SEC-10) ; masqué à l'écran sauf les 4 derniers caractères.
    number                varchar(40),
    public_id             varchar(200) NOT NULL,
    content_type          varchar(40)  NOT NULL,
    expires_on            date,
    status                varchar(10)  NOT NULL DEFAULT 'EN_ATTENTE' CHECK (status IN ('EN_ATTENTE', 'VALIDE', 'REFUSE')),
    rejection_reason      varchar(500),
    reviewed_at           timestamptz,
    reviewed_by           uuid REFERENCES users (id),
    -- Renseigné quand un établissement a validé au guichet, sur présentation des originaux.
    reviewed_at_parking_id uuid REFERENCES parkings (id),
    deleted_at            timestamptz,
    created_at            timestamptz  NOT NULL DEFAULT now(),
    updated_at            timestamptz  NOT NULL DEFAULT now(),
    created_by            uuid,
    version               bigint       NOT NULL DEFAULT 0
);

CREATE INDEX ix_identity_documents_user ON identity_documents (user_id) WHERE deleted_at IS NULL;
CREATE INDEX ix_identity_documents_pending ON identity_documents (created_at) WHERE deleted_at IS NULL AND status = 'EN_ATTENTE';

INSERT INTO settings (key, value, type, description) VALUES
    ('identity.max_documents', '6', 'INTEGER', 'Nombre maximal de pièces d''identité conservées par client (F-CLI-05)'),
    ('identity.recent_days', '30', 'INTEGER', 'Un établissement voit la photo et l''identité d''un client jusqu''à ce nombre de jours après la fin de sa réservation');
