-- Lot 4, étape 4.3 : essais et offres de prix (F-CLI-31, F-CLI-32, F-PRO-40).
CREATE TABLE test_drive_requests (
    id           uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    client_id    uuid        NOT NULL REFERENCES users (id),
    listing_id   uuid        NOT NULL REFERENCES listings (id),
    parking_id   uuid        NOT NULL REFERENCES parkings (id),
    proposed_at  timestamptz NOT NULL,
    -- Autre date proposée par l'établissement, à accepter par le client.
    counter_at   timestamptz,
    confirmed_at timestamptz,
    status       varchar(20) NOT NULL CHECK (status IN ('DEMANDEE', 'AUTRE_DATE', 'CONFIRMEE', 'REFUSEE', 'ANNULEE')),
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    created_by   uuid,
    version      bigint      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_test_drive_open ON test_drive_requests (client_id, listing_id)
    WHERE status IN ('DEMANDEE', 'AUTRE_DATE');
CREATE INDEX ix_test_drive_parking ON test_drive_requests (parking_id, created_at DESC);
CREATE INDEX ix_test_drive_client ON test_drive_requests (client_id, created_at DESC);
CREATE INDEX ix_test_drive_confirmed ON test_drive_requests (client_id, parking_id) WHERE status = 'CONFIRMEE';

CREATE TABLE price_offers (
    id             uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    client_id      uuid        NOT NULL REFERENCES users (id),
    listing_id     uuid        NOT NULL REFERENCES listings (id),
    parking_id     uuid        NOT NULL REFERENCES parkings (id),
    amount         bigint      NOT NULL CHECK (amount > 0),
    counter_amount bigint      CHECK (counter_amount > 0),
    status         varchar(20) NOT NULL CHECK (status IN
                   ('EN_ATTENTE', 'CONTRE_OFFRE', 'ACCEPTEE', 'REFUSEE', 'EXPIREE', 'ANNULEE')),
    -- Heure limite de la réponse en cours ; pour une offre acceptée, fin de validité du prix (blocage d'achat).
    expires_at     timestamptz NOT NULL,
    agreed_amount  bigint,
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    created_by     uuid,
    version        bigint      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_price_offer_active ON price_offers (client_id, listing_id)
    WHERE status IN ('EN_ATTENTE', 'CONTRE_OFFRE');
CREATE INDEX ix_price_offer_parking ON price_offers (parking_id, created_at DESC);
CREATE INDEX ix_price_offer_client ON price_offers (client_id, created_at DESC);
CREATE INDEX ix_price_offer_due ON price_offers (expires_at) WHERE status IN ('EN_ATTENTE', 'CONTRE_OFFRE');

INSERT INTO settings (key, value, type, description) VALUES
    ('sales.offer_expiry_hours', '72', 'INTEGER', 'Une offre ou contre-offre sans réponse expire après N heures (F-CLI-32)'),
    ('sales.accepted_offer_hours', '72', 'INTEGER', 'Un prix négocié reste valable N heures pour bloquer le véhicule (F-CLI-32, RG-30)');
