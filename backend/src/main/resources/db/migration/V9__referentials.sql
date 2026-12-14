-- Lot 2, étape 2.1 : référentiels (F-ADM-23, cahier des charges 10.2). Suppression logique (RG-05).

CREATE TABLE categories (
    id         uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    name       varchar(80) NOT NULL,
    slug       varchar(80) NOT NULL,
    position   integer     NOT NULL,
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_categories_name ON categories (lower(name)) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_categories_slug ON categories (slug) WHERE deleted_at IS NULL;

CREATE TABLE brands (
    id         uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    name       varchar(80) NOT NULL,
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_brands_name ON brands (lower(name)) WHERE deleted_at IS NULL;

CREATE TABLE models (
    id          uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    brand_id    uuid        NOT NULL REFERENCES brands (id),
    category_id uuid        NOT NULL REFERENCES categories (id),
    name        varchar(80) NOT NULL,
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_models_name ON models (brand_id, lower(name)) WHERE deleted_at IS NULL;
CREATE INDEX ix_models_category ON models (category_id);

CREATE TABLE cities (
    id         uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    name       varchar(80) NOT NULL,
    slug       varchar(80) NOT NULL,
    region     varchar(80) NOT NULL,
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_cities_name ON cities (lower(name)) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_cities_slug ON cities (slug) WHERE deleted_at IS NULL;

CREATE TABLE districts (
    id         uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    city_id    uuid        NOT NULL REFERENCES cities (id),
    name       varchar(80) NOT NULL,
    slug       varchar(80) NOT NULL,
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_districts_name ON districts (city_id, lower(name)) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_districts_slug ON districts (city_id, slug) WHERE deleted_at IS NULL;

CREATE TABLE equipment (
    id         uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    name       varchar(80) NOT NULL,
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint      NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_equipment_name ON equipment (lower(name)) WHERE deleted_at IS NULL;
