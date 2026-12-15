-- Lot 2, étape 2.6 : véhicules, photos, documents et équipements (F-PRO-10, 11, 12, 14, cahier des charges 10.3).
CREATE TABLE vehicles (
    id               uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    parking_id       uuid        NOT NULL REFERENCES parkings (id),
    -- Modèle du référentiel, ou saisie libre en attendant que l'administrateur l'ajoute.
    model_id         uuid        REFERENCES models (id),
    brand_name       varchar(80),
    model_name       varchar(80),
    category_id      uuid        REFERENCES categories (id),
    trim_level       varchar(80),
    year             smallint,
    plate_number     varchar(20),
    unregistered     boolean     NOT NULL DEFAULT false,
    vin              varchar(30),
    color            varchar(40),
    fuel             varchar(20),
    gearbox          varchar(20),
    seats            smallint,
    doors            smallint,
    mileage          integer,
    air_conditioning boolean,
    status           varchar(30) NOT NULL,
    deleted_at       timestamptz,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    created_by       uuid,
    version          bigint      NOT NULL DEFAULT 0,
    CONSTRAINT ck_vehicles_model CHECK (model_id IS NOT NULL OR (brand_name IS NOT NULL AND model_name IS NOT NULL)),
    CONSTRAINT ck_vehicles_identity CHECK (
        (unregistered AND vin IS NOT NULL AND plate_number IS NULL)
        OR (NOT unregistered AND plate_number IS NOT NULL))
);
CREATE INDEX ix_vehicles_parking_status ON vehicles (parking_id, status);
-- RG-03 : uniques parmi les véhicules ni supprimés ni vendus.
CREATE UNIQUE INDEX uq_vehicles_plate ON vehicles (plate_number) WHERE deleted_at IS NULL AND status <> 'VENDU';
CREATE UNIQUE INDEX uq_vehicles_vin ON vehicles (vin) WHERE deleted_at IS NULL AND status <> 'VENDU';

CREATE TABLE vehicle_equipment (
    vehicle_id   uuid NOT NULL REFERENCES vehicles (id) ON DELETE CASCADE,
    equipment_id uuid NOT NULL REFERENCES equipment (id),
    PRIMARY KEY (vehicle_id, equipment_id)
);

CREATE TABLE vehicle_photos (
    id         uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id uuid         NOT NULL REFERENCES vehicles (id) ON DELETE CASCADE,
    public_id  varchar(255) NOT NULL,
    -- La première est la photo principale.
    position   integer      NOT NULL,
    deleted_at timestamptz,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint       NOT NULL DEFAULT 0
);
CREATE INDEX ix_vehicle_photos_vehicle ON vehicle_photos (vehicle_id);

CREATE TABLE vehicle_documents (
    id               uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id       uuid         NOT NULL REFERENCES vehicles (id) ON DELETE CASCADE,
    type             varchar(30)  NOT NULL,
    public_id        varchar(255) NOT NULL,
    content_type     varchar(50)  NOT NULL,
    expires_at       date,
    status           varchar(20)  NOT NULL,
    rejection_reason varchar(500),
    deleted_at       timestamptz,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    created_by       uuid,
    version          bigint       NOT NULL DEFAULT 0
);
CREATE INDEX ix_vehicle_documents_vehicle ON vehicle_documents (vehicle_id);
CREATE INDEX ix_vehicle_documents_pending ON vehicle_documents (created_at) WHERE deleted_at IS NULL AND status = 'EN_ATTENTE';

INSERT INTO settings (key, value, type, description) VALUES
    ('files.vehicle.min_photos', '3', 'INTEGER', 'Photos nécessaires pour publier une annonce (F-PRO-11)'),
    ('files.vehicle.max_photos', '15', 'INTEGER', 'Photos par véhicule (F-PRO-11)'),
    ('files.vehicle.max_side', '2000', 'INTEGER', 'Plus grand côté d''une photo de véhicule, en pixels'),
    ('files.vehicle.max_documents', '20', 'INTEGER', 'Documents déposés par véhicule, remplacements compris');
