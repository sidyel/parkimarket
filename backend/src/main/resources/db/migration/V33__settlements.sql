-- Lot 3, étape 3.9 : règlements entre la plateforme et les propriétaires (F-ADM-33, F-ADM-34, F-PRO-63).

CREATE TABLE settlements (
    id                    uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id              uuid         NOT NULL REFERENCES users (id),
    -- Le sens découle du solde net : la plateforme verse (net positif) ou le propriétaire paie (net négatif).
    direction             varchar(20)  NOT NULL CHECK (direction IN ('PLATEFORME_VERSE', 'PROPRIETAIRE_VERSE')),
    amount                bigint       NOT NULL CHECK (amount >= 0),
    method                varchar(20)  NOT NULL CHECK (method IN
        ('ESPECES', 'WAVE', 'ORANGE_MONEY', 'FREE_MONEY', 'VIREMENT', 'COMPENSATION')),
    reference             varchar(100),
    note                  varchar(300),
    -- Montants soldés d'un coup : reversements dus et commissions dues, figés à l'enregistrement.
    platform_owed         bigint       NOT NULL CHECK (platform_owed >= 0),
    owner_owed            bigint       NOT NULL CHECK (owner_owed >= 0),
    -- Un règlement inverse corrige une erreur : il renvoie au règlement qu'il annule.
    reverses_settlement_id uuid        UNIQUE REFERENCES settlements (id),
    created_at            timestamptz  NOT NULL DEFAULT now(),
    updated_at            timestamptz  NOT NULL DEFAULT now(),
    created_by            uuid,
    version               bigint       NOT NULL DEFAULT 0
);

CREATE INDEX ix_settlements_owner ON settlements (owner_id, created_at DESC);

-- Un règlement enregistré ne se modifie ni ne se supprime jamais : une erreur se corrige par un règlement inverse.
CREATE FUNCTION settlements_immutable() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'Un règlement enregistré ne se modifie pas : enregistrez un règlement inverse';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER settlements_no_change
    BEFORE UPDATE OR DELETE ON settlements
    FOR EACH ROW EXECUTE FUNCTION settlements_immutable();
