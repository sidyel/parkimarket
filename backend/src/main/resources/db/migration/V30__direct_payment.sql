-- Lot 3, étape 3.6 : paiement direct, acompte, commissions dues, alertes (8.4, RG-18, F-PRO-31, F-PRO-34).

-- F-PRO-05, 8.1 : acompte sécurisé exigé pour un paiement direct, de 0 à 50 % (vide : 0).
ALTER TABLE rental_policies ADD COLUMN direct_deposit_percent integer CHECK (direct_deposit_percent BETWEEN 0 AND 50);

-- Part payée en ligne : le total, l'acompte en mode mixte, rien en paiement direct. Heure limite de réponse de
-- l'établissement en confirmation manuelle (RG-18).
ALTER TABLE reservations
    ADD COLUMN online_amount          bigint NOT NULL DEFAULT 0 CHECK (online_amount >= 0),
    ADD COLUMN confirmation_deadline  timestamptz;
UPDATE reservations SET online_amount = total_amount WHERE payment_mode = 'EN_LIGNE';

-- 8.4 : encaissement saisi par l'établissement, confirmé (ou contesté) par le client.
ALTER TABLE payments
    ADD COLUMN received_amount                bigint CHECK (received_amount > 0),
    ADD COLUMN received_by                    uuid REFERENCES users (id),
    ADD COLUMN received_at                    timestamptz,
    ADD COLUMN client_confirmed               boolean,
    ADD COLUMN client_answered_at             timestamptz,
    ADD COLUMN client_confirmed_automatically boolean NOT NULL DEFAULT false;

-- 10.4, 9.6 : commission due par l'établissement (espèces) ou retenue par la plateforme (en ligne, 3.8).
CREATE TABLE commissions (
    id               uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    parking_id       uuid         NOT NULL REFERENCES parkings (id),
    owner_id         uuid         NOT NULL REFERENCES users (id),
    transaction_type varchar(20)  NOT NULL CHECK (transaction_type IN
        ('LOCATION', 'PLACE', 'VENTE', 'ABONNEMENT', 'MISE_EN_AVANT', 'FRAIS')),
    transaction_id   uuid         NOT NULL,
    payment_id       uuid         REFERENCES payments (id),
    -- Taux figé à la création de la transaction ; base = montant réellement reçu (8.4).
    base_amount      bigint       NOT NULL CHECK (base_amount >= 0),
    rate_bp          integer      NOT NULL CHECK (rate_bp BETWEEN 0 AND 10000),
    amount           bigint       NOT NULL CHECK (amount >= 0),
    direction        varchar(25)  NOT NULL CHECK (direction IN ('RETENUE', 'DUE_PAR_PROPRIETAIRE')),
    status           varchar(10)  NOT NULL DEFAULT 'A_REGLER' CHECK (status IN ('A_REGLER', 'REGLEE', 'ANNULEE')),
    -- Le client conteste l'encaissement : la commission n'est pas réclamée tant que l'alerte n'est pas traitée.
    blocked_at       timestamptz,
    blocked_reason   varchar(300),
    settlement_id    uuid,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    created_by       uuid,
    version          bigint       NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uq_commissions_payment ON commissions (payment_id, direction)
    WHERE payment_id IS NOT NULL AND status <> 'ANNULEE';
CREATE INDEX ix_commissions_owner ON commissions (owner_id, status);

-- F-ADM-02 : alertes « À traiter » de l'administrateur.
CREATE TABLE admin_alerts (
    id          uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    type        varchar(40)  NOT NULL,
    entity_type varchar(40)  NOT NULL,
    entity_id   uuid         NOT NULL,
    parking_id  uuid         REFERENCES parkings (id),
    detail      varchar(500) NOT NULL,
    resolved_at timestamptz,
    resolved_by uuid         REFERENCES users (id),
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now(),
    created_by  uuid,
    version     bigint       NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uq_admin_alerts_open ON admin_alerts (type, entity_id) WHERE resolved_at IS NULL;
CREATE INDEX ix_admin_alerts_open ON admin_alerts (created_at) WHERE resolved_at IS NULL;

INSERT INTO settings (key, value, type, description) VALUES
    ('rental.confirmation_hours', '24', 'INTEGER', 'Délai de réponse de l''établissement en confirmation manuelle, en heures (RG-18)'),
    ('rental.no_show_delay_minutes', '120', 'INTEGER', 'Délai après le début avant de marquer le client non présenté, en minutes (8.4)'),
    ('payment.client_confirmation_hours', '72', 'INTEGER', 'Sans réponse du client après l''encaissement, le paiement direct est considéré comme confirmé, en heures'),
    ('payment.default_deposit_percent', '30', 'INTEGER', 'Acompte proposé par défaut, en % du total, en mode mixte (8.1)'),
    ('payment.no_show_limit', '2', 'INTEGER', 'Absences à partir desquelles le client ne peut plus payer en direct sans acompte (8.4)'),
    ('payment.no_show_min_deposit_percent', '30', 'INTEGER', 'Acompte minimal, en % du total, pour un client qui a atteint la limite d''absences');
