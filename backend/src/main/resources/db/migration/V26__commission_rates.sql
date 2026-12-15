-- Lot 3, étape 3.2 : taux de commission modifiables par l'administrateur (F-ADM-31, section 8.2).
-- Un taux s'écrit en points de base (1 000 = 10 %). Un taux ne change jamais : un nouveau taux ferme
-- l'ancien (valid_to) ; l'historique d'un même type et d'un même établissement ne se chevauche pas.
CREATE TABLE commission_rates (
    id               uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_type varchar(30)  NOT NULL,
    parking_id       uuid         REFERENCES parkings (id),
    rate_bp          integer      NOT NULL,
    cap              bigint,
    valid_from       timestamptz  NOT NULL,
    valid_to         timestamptz,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    created_by       uuid,
    version          bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_commission_type CHECK (transaction_type IN ('LOCATION', 'VENTE', 'PLACE', 'SERVICE_FEE', 'IMPORT')),
    CONSTRAINT ck_commission_rate CHECK (rate_bp BETWEEN 0 AND 10000),
    CONSTRAINT ck_commission_cap CHECK (cap IS NULL OR (cap > 0 AND transaction_type = 'VENTE')),
    CONSTRAINT ck_commission_period CHECK (valid_to IS NULL OR valid_to > valid_from),
    CONSTRAINT ex_commission_no_overlap EXCLUDE USING gist (
        transaction_type WITH =,
        (COALESCE(parking_id, '00000000-0000-0000-0000-000000000000'::uuid)) WITH =,
        tstzrange(valid_from, valid_to) WITH &&)
);

CREATE INDEX ix_commission_rates_parking ON commission_rates (parking_id) WHERE parking_id IS NOT NULL;

-- Seul valid_to peut changer : le taux, le plafond, le type, l'établissement et la date de début sont figés,
-- pour qu'aucune transaction ne voie son taux bouger.
CREATE FUNCTION commission_rates_immutable() RETURNS trigger AS $$
BEGIN
    IF NEW.transaction_type IS DISTINCT FROM OLD.transaction_type
        OR NEW.parking_id IS DISTINCT FROM OLD.parking_id
        OR NEW.rate_bp IS DISTINCT FROM OLD.rate_bp
        OR NEW.cap IS DISTINCT FROM OLD.cap
        OR NEW.valid_from IS DISTINCT FROM OLD.valid_from THEN
        RAISE EXCEPTION 'Un taux de commission ne se modifie pas : créez un nouveau taux';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_commission_rates_immutable
    BEFORE UPDATE ON commission_rates
    FOR EACH ROW EXECUTE FUNCTION commission_rates_immutable();

-- Valeurs de départ de la section 8.2 ; l'administrateur les change ensuite.
INSERT INTO commission_rates (transaction_type, rate_bp, cap, valid_from) VALUES
    ('LOCATION', 1000, NULL, '2000-01-01T00:00:00Z'),
    ('PLACE', 1000, NULL, '2000-01-01T00:00:00Z'),
    ('VENTE', 300, 500000, '2000-01-01T00:00:00Z'),
    ('SERVICE_FEE', 0, NULL, '2000-01-01T00:00:00Z'),
    ('IMPORT', 500, NULL, '2000-01-01T00:00:00Z');
