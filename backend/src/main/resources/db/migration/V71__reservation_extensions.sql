-- 6.6 Prolongation (F-CLI-27) : le client demande, pendant la location, une nouvelle date de fin ; l'établissement
-- accepte ou refuse. Le supplément est calculé à la demande avec le tarif et le taux figés sur la réservation.
-- DEMANDEE : attend l'établissement (rien n'est bloqué) ; A_PAYER : acceptée, la nouvelle fin bloque le calendrier
-- jusqu'au paiement en ligne ; APPLIQUEE : en vigueur ; REFUSEE, EXPIREE (sans réponse), NON_PAYEE (délai de paiement
-- dépassé : l'ancienne date de fin revient).
CREATE TABLE reservation_extensions (
    id                uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    reservation_id    uuid         NOT NULL REFERENCES reservations (id) ON DELETE CASCADE,
    status            varchar(12)  NOT NULL CHECK (status IN
        ('DEMANDEE', 'A_PAYER', 'APPLIQUEE', 'REFUSEE', 'EXPIREE', 'NON_PAYEE')),
    previous_end_at   timestamptz  NOT NULL,
    requested_end_at  timestamptz  NOT NULL,
    days_after        integer      NOT NULL CHECK (days_after >= 1),
    supplement        bigint       NOT NULL CHECK (supplement >= 0),
    commission        bigint       NOT NULL CHECK (commission >= 0),
    rate_bp           integer      NOT NULL CHECK (rate_bp BETWEEN 0 AND 10000),
    online            boolean      NOT NULL,
    answer_by         timestamptz  NOT NULL,
    payment_expires_at timestamptz,
    decided_at        timestamptz,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    created_by        uuid,
    version           bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_reservation_extensions_period CHECK (requested_end_at > previous_end_at)
);

-- Une seule demande en cours par réservation (F-CLI-27).
CREATE UNIQUE INDEX uq_reservation_extensions_active
    ON reservation_extensions (reservation_id) WHERE status IN ('DEMANDEE', 'A_PAYER');
CREATE INDEX ix_reservation_extensions_reservation ON reservation_extensions (reservation_id, created_at DESC);

INSERT INTO settings (key, value, type, description) VALUES
    ('rental.extension_answer_hours', '12', 'INTEGER',
     'Délai de réponse de l''établissement à une demande de prolongation, en heures (F-CLI-27)');
