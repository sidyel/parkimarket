-- Lot 3, étape 3.8 : libération des fonds, reversements et soldes (8.7, F-PRO-06, F-PRO-62, F-ADM-32).

ALTER TABLE reservations
    ADD COLUMN handed_over_at timestamptz,
    ADD COLUMN returned_at    timestamptz;

-- F-PRO-06 : coordonnées de reversement, facultatives (leur absence alerte l'administrateur, ne bloque jamais).
CREATE TABLE payout_accounts (
    id          uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id    uuid         NOT NULL UNIQUE REFERENCES users (id),
    method      varchar(20)  NOT NULL CHECK (method IN ('WAVE', 'ORANGE_MONEY', 'FREE_MONEY', 'VIREMENT')),
    account     varchar(60)  NOT NULL,
    holder_name varchar(120),
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now(),
    created_by  uuid,
    version     bigint       NOT NULL DEFAULT 0
);

-- 8.7 : ce que la plateforme doit reverser à l'établissement, libéré en une ou deux fois.
CREATE TABLE payouts (
    id               uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    parking_id       uuid         NOT NULL REFERENCES parkings (id),
    owner_id         uuid         NOT NULL REFERENCES users (id),
    transaction_type varchar(20)  NOT NULL,
    transaction_id   uuid         NOT NULL,
    amount           bigint       NOT NULL CHECK (amount > 0),
    status           varchar(12)  NOT NULL DEFAULT 'A_REVERSER' CHECK (status IN ('A_REVERSER', 'REVERSE')),
    settlement_id    uuid,
    released_at      timestamptz  NOT NULL,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    created_by       uuid,
    version          bigint       NOT NULL DEFAULT 0
);

CREATE INDEX ix_payouts_owner ON payouts (owner_id, status);
CREATE INDEX ix_payouts_transaction ON payouts (transaction_id);

-- Une commission retenue à la libération n'est rattachée à aucun paiement : il peut y en avoir deux par location.
DROP INDEX uq_commissions_payment;
CREATE UNIQUE INDEX uq_commissions_payment ON commissions (payment_id, direction)
    WHERE payment_id IS NOT NULL AND status <> 'ANNULEE';
CREATE INDEX ix_commissions_transaction ON commissions (transaction_id);

INSERT INTO settings (key, value, type, description) VALUES
    ('payment.auto_release_hours', '48', 'INTEGER', 'Libération automatique des fonds N heures après la fin prévue de la location (8.7)'),
    ('payment.long_rental_days', '7', 'INTEGER', 'Au-delà de N jours de location, les fonds sont libérés en deux fois (8.7)'),
    ('payment.long_rental_first_release_percent', '50', 'INTEGER', 'Part libérée à la première échéance d''une longue location, en %'),
    ('payment.long_rental_first_release_hours', '24', 'INTEGER', 'Première libération N heures après « Véhicule remis »');
