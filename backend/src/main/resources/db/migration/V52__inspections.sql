-- Lot 5, étape 5.1 : états des lieux (F-PRO-32, F-PRO-33, F-CLI-28, 10.3).
CREATE TABLE inspections (
    id             uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    reservation_id uuid         NOT NULL REFERENCES reservations (id),
    type           varchar(10)  NOT NULL CHECK (type IN ('DEPART', 'RETOUR')),
    mileage        integer      NOT NULL CHECK (mileage >= 0),
    fuel_level     integer      NOT NULL CHECK (fuel_level BETWEEN 0 AND 8),
    notes          varchar(1000),
    damages        jsonb        NOT NULL DEFAULT '[]'::jsonb,
    performed_by   uuid         NOT NULL REFERENCES users (id),
    performed_at   timestamptz  NOT NULL,
    sign_until     timestamptz  NOT NULL,
    signed_at      timestamptz,
    created_at     timestamptz  NOT NULL DEFAULT now(),
    updated_at     timestamptz  NOT NULL DEFAULT now(),
    created_by     uuid,
    version        bigint       NOT NULL DEFAULT 0,
    CONSTRAINT uq_inspection_reservation_type UNIQUE (reservation_id, type)
);

CREATE TABLE inspection_photos (
    id            uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    inspection_id uuid         NOT NULL REFERENCES inspections (id),
    file_id       varchar(200) NOT NULL,
    angle         varchar(30),
    position      integer      NOT NULL,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now(),
    created_by    uuid,
    version       bigint       NOT NULL DEFAULT 0
);

CREATE INDEX ix_inspection_photos_inspection ON inspection_photos (inspection_id, position);

INSERT INTO settings (key, value, type, description) VALUES
    ('inspection.min_photos', '6', 'INTEGER', 'Photos au moins, au départ (F-PRO-32)'),
    ('inspection.max_photos', '20', 'INTEGER', 'Photos au plus par état des lieux'),
    ('inspection.signature_hours', '24', 'INTEGER', 'Heures laissées au client pour signer un état des lieux (F-CLI-28)');
