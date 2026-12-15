-- Lot 2, étape 2.7 : annonces de location et de vente (F-PRO-20, F-PRO-21, F-PRO-24, F-ADM-20, 9.6).
CREATE TABLE listings (
    id                  uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id          uuid         NOT NULL REFERENCES vehicles (id),
    parking_id          uuid         NOT NULL REFERENCES parkings (id),
    type                varchar(10)  NOT NULL,
    status              varchar(20)  NOT NULL,
    -- Titre en ligne : généré (marque, modèle, année, ville) tant que title_custom est faux.
    title               varchar(150) NOT NULL,
    title_custom        boolean      NOT NULL DEFAULT false,
    description         varchar(4000),
    short_code          varchar(8)   NOT NULL,
    status_reason       varchar(500),
    suspended_by_admin  boolean      NOT NULL DEFAULT false,
    submitted_at        timestamptz,
    published_at        timestamptz,
    reviewed_at         timestamptz,
    reviewed_by         uuid,
    -- Modification en attente d'une annonce publiée par un établissement sans badge (précision C).
    pending_text        boolean      NOT NULL DEFAULT false,
    pending_title       varchar(150),
    pending_description varchar(4000),
    pending_photos      boolean      NOT NULL DEFAULT false,
    change_reason       varchar(500),
    deleted_at          timestamptz,
    created_at          timestamptz  NOT NULL DEFAULT now(),
    updated_at          timestamptz  NOT NULL DEFAULT now(),
    created_by          uuid,
    version             bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_listings_type CHECK (type IN ('LOCATION', 'VENTE'))
);
CREATE UNIQUE INDEX uq_listings_vehicle_type ON listings (vehicle_id, type) WHERE status <> 'ARCHIVEE';
CREATE UNIQUE INDEX uq_listings_short_code ON listings (short_code);
CREATE INDEX ix_listings_parking ON listings (parking_id, status);
-- Section 10.4.
CREATE INDEX ix_listings_status_type ON listings (status, type);

CREATE TABLE rental_terms (
    listing_id              uuid   PRIMARY KEY REFERENCES listings (id) ON DELETE CASCADE,
    price_per_day           bigint NOT NULL CHECK (price_per_day > 0),
    price_per_week          bigint CHECK (price_per_week > 0),
    price_per_month         bigint CHECK (price_per_month > 0),
    chauffeur_price_per_day bigint CHECK (chauffeur_price_per_day >= 0),
    deposit                 bigint CHECK (deposit >= 0),
    min_days                integer NOT NULL CHECK (min_days >= 1),
    max_days                integer NOT NULL,
    CONSTRAINT ck_rental_days CHECK (max_days >= min_days)
);

CREATE TABLE sale_terms (
    listing_id          uuid    PRIMARY KEY REFERENCES listings (id) ON DELETE CASCADE,
    price               bigint  NOT NULL CHECK (price > 0),
    negotiable          boolean NOT NULL DEFAULT false,
    condition           varchar(10),
    warranty_months     integer CHECK (warranty_months >= 0),
    maintenance_history varchar(2000),
    deposit_amount      bigint CHECK (deposit_amount >= 0)
);

CREATE TABLE listing_options (
    listing_id   uuid        NOT NULL REFERENCES listings (id) ON DELETE CASCADE,
    position     integer     NOT NULL,
    name         varchar(80) NOT NULL,
    price        bigint      NOT NULL CHECK (price >= 0),
    pricing_unit varchar(10) NOT NULL,
    PRIMARY KEY (listing_id, position)
);

-- Photos en ligne d'une annonce publiée ; les photos courantes du véhicule peuvent en différer.
CREATE TABLE listing_photos (
    listing_id uuid    NOT NULL REFERENCES listings (id) ON DELETE CASCADE,
    position   integer NOT NULL,
    photo_id   uuid    NOT NULL REFERENCES vehicle_photos (id) ON DELETE CASCADE,
    PRIMARY KEY (listing_id, position)
);

CREATE TABLE rental_policies (
    parking_id           uuid        PRIMARY KEY REFERENCES parkings (id) ON DELETE CASCADE,
    default_deposit      bigint      CHECK (default_deposit >= 0),
    min_driver_age       integer     NOT NULL CHECK (min_driver_age BETWEEN 18 AND 99),
    min_license_years    integer     NOT NULL CHECK (min_license_years BETWEEN 0 AND 60),
    km_included_per_day  integer     CHECK (km_included_per_day > 0),
    extra_km_price       bigint      CHECK (extra_km_price >= 0),
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    created_by           uuid,
    version              bigint      NOT NULL DEFAULT 0
);

-- RG-04 et précision D : la seule définition d'une annonce visible du public.
CREATE VIEW visible_listings AS
SELECT l.id
FROM listings l
         JOIN vehicles v ON v.id = l.vehicle_id
         JOIN parkings p ON p.id = l.parking_id
         JOIN users u ON u.id = p.owner_id
WHERE l.status = 'PUBLIEE'
  AND l.deleted_at IS NULL
  AND v.deleted_at IS NULL
  AND v.status NOT IN ('VENDU', 'INACTIF')
  AND p.status = 'VALIDE'
  AND p.deleted_at IS NULL
  AND u.status = 'ACTIF';

INSERT INTO settings (key, value, type, description) VALUES
    ('rental.min_driver_age', '21', 'INTEGER', 'Âge minimum du conducteur, location sans chauffeur (RG-14)'),
    ('rental.min_license_years', '2', 'INTEGER', 'Ancienneté minimale du permis, en années (RG-14)'),
    ('rental.default_min_days', '1', 'INTEGER', 'Durée minimale de location par défaut, en jours'),
    ('rental.max_days', '30', 'INTEGER', 'Durée maximale de location par défaut, en jours (RG-12)'),
    ('listings.max_options', '10', 'INTEGER', 'Options payantes par annonce');
