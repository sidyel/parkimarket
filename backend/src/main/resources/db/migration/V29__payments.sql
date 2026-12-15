-- Lot 3, étape 3.5 : paiement en ligne (8.6, 9.6, SEC-07, F-CLI-50).

-- Un paiement en ligne non confirmé à cette heure expire (9.6) ; vide une fois la réservation payée.
ALTER TABLE reservations ADD COLUMN payment_expires_at timestamptz;

INSERT INTO settings (key, value, type, description) VALUES
    ('payment.expiry_minutes', '15', 'INTEGER', 'Délai pour payer en ligne avant l''expiration de la réservation, en minutes (8.6)'),
    ('payment.max_pending_per_client', '3', 'INTEGER', 'Réservations en attente de paiement par client, contre le blocage abusif des calendriers');

CREATE SEQUENCE payment_number_seq;

CREATE TABLE payments (
    id               uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    reference        varchar(20)  NOT NULL,
    transaction_type varchar(20)  NOT NULL CHECK (transaction_type IN
        ('LOCATION', 'PLACE', 'VENTE', 'ABONNEMENT', 'MISE_EN_AVANT', 'FRAIS')),
    transaction_id   uuid         NOT NULL,
    payer_id         uuid         NOT NULL REFERENCES users (id),
    parking_id       uuid         REFERENCES parkings (id),
    purpose          varchar(30)  NOT NULL CHECK (purpose IN ('ACOMPTE', 'TOTAL', 'SOLDE', 'FRAIS_SUPPLEMENTAIRES')),
    mode             varchar(10)  NOT NULL CHECK (mode IN ('EN_LIGNE', 'ESPECES')),
    provider         varchar(10)  CHECK (provider IN ('PAYDUNYA', 'CINETPAY', 'MOCK')),
    channel          varchar(15)  CHECK (channel IN ('WAVE', 'ORANGE_MONEY', 'FREE_MONEY', 'CARTE', 'ESPECES')),
    amount           bigint       NOT NULL CHECK (amount > 0),
    status           varchar(25)  NOT NULL CHECK (status IN ('INITIE', 'SUCCES', 'ECHOUE', 'ANNULE',
        'EN_ATTENTE_ESPECES', 'ENCAISSE', 'REMBOURSE', 'PARTIELLEMENT_REMBOURSE')),
    provider_ref     varchar(100),
    checkout_url     varchar(500),
    idempotency_key  varchar(100),
    confirmed_at     timestamptz,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    created_by       uuid,
    version          bigint       NOT NULL DEFAULT 0,
    CONSTRAINT uq_payments_reference UNIQUE (reference)
);

-- Un double clic, ou deux appareils, ne crée jamais deux paiements avec la même clé.
CREATE UNIQUE INDEX uq_payments_idempotency ON payments (payer_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
-- Un seul paiement en cours par transaction.
CREATE UNIQUE INDEX uq_payments_pending ON payments (transaction_type, transaction_id) WHERE status = 'INITIE';
CREATE UNIQUE INDEX uq_payments_provider_ref ON payments (provider, provider_ref) WHERE provider_ref IS NOT NULL;
CREATE INDEX ix_payments_payer ON payments (payer_id, created_at DESC);
CREATE INDEX ix_payments_transaction ON payments (transaction_type, transaction_id);

CREATE TABLE refunds (
    id           uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id   uuid         NOT NULL REFERENCES payments (id),
    amount       bigint       NOT NULL CHECK (amount > 0),
    reason       varchar(300) NOT NULL,
    status       varchar(10)  NOT NULL CHECK (status IN ('DEMANDE', 'REUSSI', 'ECHOUE')),
    provider_ref varchar(100),
    requested_by uuid         REFERENCES users (id),
    created_at   timestamptz  NOT NULL DEFAULT now(),
    updated_at   timestamptz  NOT NULL DEFAULT now(),
    created_by   uuid,
    version      bigint       NOT NULL DEFAULT 0
);

CREATE INDEX ix_refunds_payment ON refunds (payment_id);

-- SEC-07 : chaque événement de l'agrégateur n'est enregistré, donc traité, qu'une seule fois.
CREATE TABLE payment_webhook_events (
    id           uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    provider     varchar(20)  NOT NULL,
    event_id     varchar(100) NOT NULL,
    payload      jsonb        NOT NULL,
    received_at  timestamptz  NOT NULL DEFAULT now(),
    processed_at timestamptz,
    error        varchar(300),
    CONSTRAINT uq_payment_webhook_events UNIQUE (provider, event_id)
);

-- ShedLock : un seul serveur exécute chaque tâche planifiée à la fois.
CREATE TABLE shedlock (
    name       varchar(64)  PRIMARY KEY,
    lock_until timestamp(3) NOT NULL,
    locked_at  timestamp(3) NOT NULL,
    locked_by  varchar(255) NOT NULL
);
