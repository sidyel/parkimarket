-- Lot 2, étape 2.3 : demande d'établissement (F-PRO-01, F-PRO-03, cahier des charges 10.1).
CREATE TABLE parkings (
    id          uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id    uuid         NOT NULL REFERENCES users (id),
    type        varchar(30)  NOT NULL,
    country     varchar(2)   NOT NULL DEFAULT 'SN',
    name        varchar(120) NOT NULL,
    slug        varchar(140) NOT NULL,
    description text,
    ninea       varchar(30)  NOT NULL,
    rccm        varchar(50)  NOT NULL,
    phone       varchar(20)  NOT NULL,
    address     varchar(200) NOT NULL,
    city_id     uuid         NOT NULL REFERENCES cities (id),
    district_id uuid         REFERENCES districts (id),
    latitude    numeric(9, 6),
    longitude   numeric(9, 6),
    status      varchar(30)  NOT NULL,
    verified    boolean      NOT NULL DEFAULT false,
    deleted_at  timestamptz,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now(),
    created_by  uuid,
    version     bigint       NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_parkings_slug ON parkings (slug);
CREATE INDEX ix_parkings_owner ON parkings (owner_id);
CREATE INDEX ix_parkings_status ON parkings (status);

CREATE TABLE parking_documents (
    id           uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    parking_id   uuid         NOT NULL REFERENCES parkings (id),
    type         varchar(20)  NOT NULL,
    -- Identifiant dans le stockage, jamais une adresse.
    public_id    varchar(200) NOT NULL,
    content_type varchar(40)  NOT NULL,
    status       varchar(20)  NOT NULL,
    deleted_at   timestamptz,
    created_at   timestamptz  NOT NULL DEFAULT now(),
    updated_at   timestamptz  NOT NULL DEFAULT now(),
    created_by   uuid,
    version      bigint       NOT NULL DEFAULT 0
);
CREATE INDEX ix_parking_documents_parking ON parking_documents (parking_id);

CREATE TABLE parking_photos (
    id         uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    parking_id uuid         NOT NULL REFERENCES parkings (id),
    public_id  varchar(200) NOT NULL,
    deleted_at timestamptz,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint       NOT NULL DEFAULT 0
);
CREATE INDEX ix_parking_photos_parking ON parking_photos (parking_id);

INSERT INTO settings (key, value, type, description) VALUES
    ('establishments.max_pending', '5', 'INTEGER', 'Demandes d''établissement en attente par compte'),
    ('files.establishment.max_photos', '10', 'INTEGER', 'Photos par établissement'),
    ('files.establishment.max_side', '2400', 'INTEGER', 'Plus grand côté d''une photo d''établissement, en pixels'),
    ('files.document.max_bytes', '10485760', 'INTEGER', 'Taille maximale d''un document, en octets'),
    ('files.document.max_side', '4000', 'INTEGER', 'Plus grand côté d''un document photographié, en pixels'),
    ('files.document.max_count', '20', 'INTEGER', 'Documents déposés par établissement, remplacés compris'),
    ('files.document.link_seconds', '60', 'INTEGER', 'Durée de validité du lien signé d''un document, en secondes');
