-- F-PRO-50, F-PRO-51 : zones, places et tarifs d'un établissement (10.2).
CREATE TABLE parking_zones (
    id         uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    parking_id uuid         NOT NULL REFERENCES parkings (id),
    name       varchar(80)  NOT NULL,
    deleted_at timestamptz,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint       NOT NULL DEFAULT 0
);
-- Une zone supprimée reste en base : ses anciennes places (réservées par le passé) la référencent encore.
CREATE UNIQUE INDEX uq_parking_zones_name ON parking_zones (parking_id, name) WHERE deleted_at IS NULL;

CREATE TABLE parking_spots (
    id              uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    zone_id         uuid         NOT NULL REFERENCES parking_zones (id),
    parking_id      uuid         NOT NULL REFERENCES parkings (id),
    number          varchar(20)  NOT NULL,
    type            varchar(15)  NOT NULL CHECK (type IN ('COUVERTE', 'EXTERIEURE', 'GARDIENNEE')),
    size            varchar(15)  NOT NULL CHECK (size IN ('MOTO', 'VOITURE', 'UTILITAIRE')),
    price_per_hour  bigint       CHECK (price_per_hour > 0),
    price_per_day   bigint       CHECK (price_per_day > 0),
    price_per_month bigint       CHECK (price_per_month > 0),
    status          varchar(15)  NOT NULL DEFAULT 'DISPONIBLE' CHECK (status IN ('DISPONIBLE', 'HORS_SERVICE')),
    deleted_at      timestamptz,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    created_by      uuid,
    version         bigint       NOT NULL DEFAULT 0,
    -- Au moins un tarif (F-PRO-51) : c'est la seule règle qui l'exige.
    CONSTRAINT ck_parking_spots_one_price CHECK (
        price_per_hour IS NOT NULL OR price_per_day IS NOT NULL OR price_per_month IS NOT NULL)
);
CREATE UNIQUE INDEX uq_parking_spots_number ON parking_spots (parking_id, number) WHERE deleted_at IS NULL;
CREATE INDEX ix_parking_spots_zone ON parking_spots (zone_id) WHERE deleted_at IS NULL;
