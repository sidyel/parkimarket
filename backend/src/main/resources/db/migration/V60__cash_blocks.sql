-- F-ADM-35 : le paiement direct est coupé pour un établissement dont la dette de commissions dépasse un plafond ou
-- une ancienneté (réglages finance.cash_debt_max_amount et finance.cash_debt_max_days), jusqu'au règlement.
-- La table garde seulement l'état déjà notifié ; la décision se recalcule à chaque réservation.
CREATE TABLE cash_blocks (
    id         uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    parking_id uuid         NOT NULL UNIQUE REFERENCES parkings (id),
    reason     varchar(20)  NOT NULL CHECK (reason IN ('MONTANT', 'ANCIENNETE')),
    blocked_at timestamptz  NOT NULL,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint       NOT NULL DEFAULT 0
);
