-- Lot 3, étape 3.3 : réservations de location, maintenance et calendrier (RG-10, RG-11, F-PRO-05, F-PRO-15).

-- Politique de l'établissement (F-PRO-05). Une valeur absente prend le réglage par défaut de la plateforme.
ALTER TABLE rental_policies
    ADD COLUMN preparation_margin_minutes integer CHECK (preparation_margin_minutes BETWEEN 0 AND 1440),
    ADD COLUMN cancellation_policy        varchar(10) CHECK (cancellation_policy IN ('SOUPLE', 'MODEREE', 'STRICTE')),
    ADD COLUMN auto_confirm               boolean;

INSERT INTO settings (key, value, type, description) VALUES
    ('rental.preparation_margin_minutes', '120', 'INTEGER', 'Marge de préparation après chaque location, en minutes (RG-10)'),
    ('rental.default_cancellation_policy', 'MODEREE', 'STRING', 'Politique d''annulation par défaut : SOUPLE, MODEREE ou STRICTE (9.3)'),
    ('rental.default_auto_confirm', 'true', 'BOOLEAN', 'Confirmation automatique des réservations par défaut (F-PRO-05)'),
    ('rental.availability_max_days', '366', 'INTEGER', 'Durée maximale de la fenêtre du calendrier d''une annonce, en jours');

CREATE SEQUENCE reservation_number_seq;

-- Une colonne générée exige une expression immutable. Ajouter des minutes (jamais de jours ni de mois) à un instant
-- ne dépend pas du fuseau : la fonction est donc immutable en pratique, même si PostgreSQL ne peut pas le déduire.
CREATE FUNCTION reservation_period(start_at timestamptz, end_at timestamptz, margin_minutes integer)
    RETURNS tstzrange
    LANGUAGE sql IMMUTABLE PARALLEL SAFE
    RETURN tstzrange(start_at, end_at + make_interval(mins => margin_minutes));

-- period = du début à la fin prévue plus la marge de préparation, copiée sur la réservation à sa création : changer
-- la marge de l'établissement ne touche pas les réservations existantes. Les secondes sont exactes (epoch entier).
CREATE TABLE reservations (
    id                         uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    reference                  varchar(20)  NOT NULL,
    client_id                  uuid         NOT NULL REFERENCES users (id),
    listing_id                 uuid         NOT NULL REFERENCES listings (id),
    vehicle_id                 uuid         NOT NULL REFERENCES vehicles (id),
    parking_id                 uuid         NOT NULL REFERENCES parkings (id),
    start_at                   timestamptz  NOT NULL,
    end_at                     timestamptz  NOT NULL,
    preparation_margin_minutes integer      NOT NULL CHECK (preparation_margin_minutes >= 0),
    period                     tstzrange    GENERATED ALWAYS AS (
        reservation_period(start_at, end_at, preparation_margin_minutes)
    ) STORED,
    days                       integer      NOT NULL CHECK (days >= 1),
    with_chauffeur             boolean      NOT NULL,
    status                     varchar(30)  NOT NULL,
    payment_mode               varchar(10)  NOT NULL,
    base_amount                bigint       NOT NULL CHECK (base_amount >= 0),
    chauffeur_amount           bigint       NOT NULL CHECK (chauffeur_amount >= 0),
    options_amount             bigint       NOT NULL CHECK (options_amount >= 0),
    discount_amount            bigint       NOT NULL CHECK (discount_amount >= 0),
    service_fee                bigint       NOT NULL CHECK (service_fee >= 0),
    extra_fees                 bigint       NOT NULL DEFAULT 0 CHECK (extra_fees >= 0),
    total_amount               bigint       NOT NULL CHECK (total_amount >= 0),
    deposit_amount             bigint       NOT NULL CHECK (deposit_amount >= 0),
    deposit_status             varchar(20)  NOT NULL DEFAULT 'NON_PERCUE',
    commission_rate_id         uuid         NOT NULL REFERENCES commission_rates (id),
    commission_rate_bp         integer      NOT NULL CHECK (commission_rate_bp BETWEEN 0 AND 10000),
    cancelled_at               timestamptz,
    cancel_reason              varchar(500),
    created_by_counter         boolean      NOT NULL DEFAULT false,
    created_at                 timestamptz  NOT NULL DEFAULT now(),
    updated_at                 timestamptz  NOT NULL DEFAULT now(),
    created_by                 uuid,
    version                    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT uq_reservations_reference UNIQUE (reference),
    CONSTRAINT ck_reservations_period CHECK (end_at > start_at),
    CONSTRAINT ck_reservations_status CHECK (status IN (
        'EN_ATTENTE_PAIEMENT', 'EN_ATTENTE_CONFIRMATION', 'CONFIRMEE', 'EN_COURS', 'TERMINEE', 'EXPIREE',
        'REFUSEE', 'ANNULEE_CLIENT', 'ANNULEE_PARKING', 'NON_PRESENTE', 'EN_LITIGE')),
    CONSTRAINT ck_reservations_payment_mode CHECK (payment_mode IN ('EN_LIGNE', 'ESPECES', 'MIXTE')),
    CONSTRAINT ck_reservations_deposit_status CHECK (
        deposit_status IN ('NON_PERCUE', 'PERCUE', 'RENDUE', 'RETENUE_PARTIELLE')),
    -- RG-10, RG-11 : pas de double réservation, marge de préparation comprise.
    CONSTRAINT ex_reservations_no_overlap EXCLUDE USING gist (vehicle_id WITH =, period WITH &&)
        WHERE (status IN ('EN_ATTENTE_PAIEMENT', 'EN_ATTENTE_CONFIRMATION', 'CONFIRMEE', 'EN_COURS'))
);

CREATE INDEX ix_reservations_client ON reservations (client_id, start_at DESC);
CREATE INDEX ix_reservations_parking ON reservations (parking_id, start_at DESC);
CREATE INDEX ix_reservations_listing ON reservations (listing_id);

CREATE TABLE reservation_options (
    reservation_id uuid        NOT NULL REFERENCES reservations (id) ON DELETE CASCADE,
    position       integer     NOT NULL,
    name           varchar(80) NOT NULL,
    price          bigint      NOT NULL CHECK (price >= 0),
    amount         bigint      NOT NULL CHECK (amount >= 0),
    PRIMARY KEY (reservation_id, position)
);

-- F-PRO-15 : périodes d'indisponibilité, dans le même calendrier que les réservations.
CREATE TABLE maintenance_periods (
    id         uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id uuid         NOT NULL REFERENCES vehicles (id),
    start_at   timestamptz  NOT NULL,
    end_at     timestamptz  NOT NULL,
    reason     varchar(200),
    period     tstzrange    GENERATED ALWAYS AS (tstzrange(start_at, end_at)) STORED,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_maintenance_period CHECK (end_at > start_at),
    CONSTRAINT ex_maintenance_no_overlap EXCLUDE USING gist (vehicle_id WITH =, period WITH &&)
);
