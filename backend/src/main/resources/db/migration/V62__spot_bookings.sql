-- F-CLI-41, F-CLI-42, F-PRO-53 : réservations de places (à l'heure, au jour, au mois), abonnements mensuels, entrées et
-- sorties avec dépassement (10.2, 8.7).
CREATE SEQUENCE spot_booking_number_seq;

CREATE TABLE spot_subscriptions (
    id              uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    client_id       uuid         NOT NULL REFERENCES users (id),
    spot_id         uuid         NOT NULL REFERENCES parking_spots (id),
    parking_id      uuid         NOT NULL REFERENCES parkings (id),
    plate_number    varchar(20)  NOT NULL,
    payment_mode    varchar(10)  NOT NULL CHECK (payment_mode IN ('EN_LIGNE', 'ESPECES', 'MIXTE')),
    status          varchar(10)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'TERMINEE')),
    ended_at        timestamptz,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    created_by      uuid,
    version         bigint       NOT NULL DEFAULT 0
);
CREATE INDEX ix_spot_subscriptions_active ON spot_subscriptions (status) WHERE status = 'ACTIVE';

CREATE TABLE spot_bookings (
    id                 uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    reference          varchar(20)  NOT NULL UNIQUE,
    client_id          uuid         NOT NULL REFERENCES users (id),
    spot_id            uuid         NOT NULL REFERENCES parking_spots (id),
    parking_id         uuid         NOT NULL REFERENCES parkings (id),
    subscription_id    uuid         REFERENCES spot_subscriptions (id),
    plate_number       varchar(20)  NOT NULL,
    unit               varchar(10)  NOT NULL CHECK (unit IN ('HEURE', 'JOUR', 'MOIS')),
    quantity           integer      NOT NULL CHECK (quantity > 0),
    start_at           timestamptz  NOT NULL,
    end_at             timestamptz  NOT NULL,
    period             tstzrange    GENERATED ALWAYS AS (tstzrange(start_at, end_at)) STORED,
    status             varchar(20)  NOT NULL CHECK (status IN
        ('EN_ATTENTE_PAIEMENT', 'CONFIRMEE', 'EN_COURS', 'TERMINEE', 'ANNULEE_CLIENT', 'ANNULEE_PARKING', 'EXPIREE')),
    payment_mode       varchar(10)  NOT NULL CHECK (payment_mode IN ('EN_LIGNE', 'ESPECES', 'MIXTE')),
    -- Montants figés à la création, en FCFA (jamais de décimales).
    unit_price         bigint       NOT NULL CHECK (unit_price > 0),
    total_amount       bigint       NOT NULL CHECK (total_amount > 0),
    online_amount      bigint       NOT NULL CHECK (online_amount >= 0),
    commission_rate_id uuid,
    commission_rate_bp integer      NOT NULL CHECK (commission_rate_bp BETWEEN 0 AND 10000),
    payment_expires_at timestamptz,
    qr_token           varchar(80)  UNIQUE,
    entered_at         timestamptz,
    exited_at          timestamptz,
    -- F-PRO-53 : dépassement facturé à l'heure entamée, payé sur place.
    overstay_hours     integer      NOT NULL DEFAULT 0 CHECK (overstay_hours >= 0),
    overstay_amount    bigint       NOT NULL DEFAULT 0 CHECK (overstay_amount >= 0),
    cancelled_at       timestamptz,
    reminded_at        timestamptz,
    created_at         timestamptz  NOT NULL DEFAULT now(),
    updated_at         timestamptz  NOT NULL DEFAULT now(),
    created_by         uuid,
    version            bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_spot_bookings_period CHECK (end_at > start_at),
    -- Pas de double réservation : même principe que pour les véhicules (RG-10).
    CONSTRAINT ex_spot_bookings_no_overlap EXCLUDE USING gist (spot_id WITH =, period WITH &&)
        WHERE (status IN ('EN_ATTENTE_PAIEMENT', 'CONFIRMEE', 'EN_COURS'))
);
CREATE INDEX ix_spot_bookings_client ON spot_bookings (client_id, created_at DESC);
CREATE INDEX ix_spot_bookings_parking ON spot_bookings (parking_id, start_at DESC);
CREATE INDEX ix_spot_bookings_subscription ON spot_bookings (subscription_id) WHERE subscription_id IS NOT NULL;

INSERT INTO settings (key, value, type, description) VALUES
    ('spots.subscription_reminder_days', '3', 'INTEGER', 'Rappel avant l''échéance d''un abonnement de place, en jours (F-CLI-42)');
