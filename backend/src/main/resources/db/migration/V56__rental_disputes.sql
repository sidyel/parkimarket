-- F-CLI-54, F-ADM-40 : litige sur une location. Un litige bloque les reversements pas encore réglés de la réservation ;
-- si le reversement est déjà réglé, le montant décidé devient une dette de l'établissement, déduite au règlement suivant.

CREATE TABLE rental_disputes (
    id              uuid          PRIMARY KEY DEFAULT gen_random_uuid(),
    reservation_id  uuid          NOT NULL REFERENCES reservations (id),
    opened_by       uuid          NOT NULL REFERENCES users (id),
    opened_by_side  varchar(10)   NOT NULL CHECK (opened_by_side IN ('CLIENT', 'PARKING')),
    reason          varchar(120)  NOT NULL,
    description     varchar(2000) NOT NULL,
    response        varchar(2000),
    responded_at    timestamptz,
    status          varchar(10)   NOT NULL DEFAULT 'OUVERT' CHECK (status IN ('OUVERT', 'TRANCHE')),
    decision        varchar(25) CHECK (decision IN ('REMBOURSEMENT_TOTAL', 'REMBOURSEMENT_PARTIEL', 'RETENUE_CAUTION', 'REJET')),
    decision_amount bigint        CHECK (decision_amount >= 0),
    decision_note   varchar(1000),
    decided_at      timestamptz,
    debt_amount     bigint        NOT NULL DEFAULT 0 CHECK (debt_amount >= 0),
    created_at      timestamptz   NOT NULL DEFAULT now(),
    updated_at      timestamptz   NOT NULL DEFAULT now(),
    created_by      uuid,
    version         bigint        NOT NULL DEFAULT 0
);
-- Un seul litige ouvert par réservation.
CREATE UNIQUE INDEX uq_rental_disputes_open ON rental_disputes (reservation_id) WHERE status = 'OUVERT';
CREATE INDEX ix_rental_disputes_reservation ON rental_disputes (reservation_id);

CREATE TABLE rental_dispute_files (
    id          uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    dispute_id  uuid        NOT NULL REFERENCES rental_disputes (id) ON DELETE CASCADE,
    file_id     varchar(300) NOT NULL,
    author      varchar(10) NOT NULL CHECK (author IN ('CLIENT', 'PARKING')),
    position    integer     NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now(),
    created_by  uuid,
    version     bigint      NOT NULL DEFAULT 0
);

-- Reversements bloqués par un litige, ou annulés par la décision.
ALTER TABLE payouts DROP CONSTRAINT payouts_status_check;
ALTER TABLE payouts ADD CONSTRAINT payouts_status_check CHECK (status IN ('A_REVERSER', 'REVERSE', 'BLOQUE', 'ANNULE'));

-- Une dette décidée par un litige est une commission « due par le propriétaire » sans base ni taux.
ALTER TABLE commissions ADD COLUMN kind varchar(12) NOT NULL DEFAULT 'COMMISSION' CHECK (kind IN ('COMMISSION', 'DETTE'));

INSERT INTO settings (key, value, type, description) VALUES
    ('dispute.rental_window_hours', '72', 'INTEGER', 'Heures après le retour pendant lesquelles un litige peut être ouvert (F-CLI-54)'),
    ('dispute.max_files', '5', 'INTEGER', 'Pièces jointes au plus par litige et par personne');
