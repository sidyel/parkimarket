-- F-PRO-33, RG-15 à RG-17 : frais du retour (retard, kilométrage, carburant, dégâts) et leur règlement.

-- Prix du carburant manquant, par huitième de réservoir, fixé par l'établissement (sans prix : pas de frais de carburant).
ALTER TABLE rental_policies ADD COLUMN fuel_price_per_eighth bigint CHECK (fuel_price_per_eighth >= 0);

-- Conditions de retour figées à la création de la réservation ; vides pour une réservation antérieure (aucun frais).
ALTER TABLE reservations ADD COLUMN daily_price bigint CHECK (daily_price >= 0);
ALTER TABLE reservations ADD COLUMN km_included_per_day integer CHECK (km_included_per_day > 0);
ALTER TABLE reservations ADD COLUMN extra_km_price bigint CHECK (extra_km_price >= 0);
ALTER TABLE reservations ADD COLUMN fuel_eighth_price bigint CHECK (fuel_eighth_price >= 0);

CREATE TABLE return_fees (
    id               uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    reservation_id   uuid        NOT NULL UNIQUE REFERENCES reservations (id),
    late_fee         bigint      NOT NULL CHECK (late_fee >= 0),
    km_fee           bigint      NOT NULL CHECK (km_fee >= 0),
    fuel_fee         bigint      NOT NULL CHECK (fuel_fee >= 0),
    damages_fee      bigint      NOT NULL CHECK (damages_fee >= 0),
    extra_km         integer     NOT NULL CHECK (extra_km >= 0),
    late_minutes     integer     NOT NULL CHECK (late_minutes >= 0),
    fuel_gap         integer     NOT NULL CHECK (fuel_gap >= 0),
    settlement       varchar(10) NOT NULL CHECK (settlement IN ('AUCUN', 'CAUTION', 'ESPECES', 'EN_LIGNE')),
    withheld         bigint      NOT NULL DEFAULT 0 CHECK (withheld >= 0),
    status           varchar(10) NOT NULL CHECK (status IN ('REGLE', 'A_PAYER')),
    rate_bp          integer     NOT NULL CHECK (rate_bp BETWEEN 0 AND 10000),
    paid_at          timestamptz,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    created_by       uuid,
    version          bigint      NOT NULL DEFAULT 0
);

INSERT INTO settings (key, value, type, description) VALUES
    ('rental.late_tolerance_minutes', '59', 'INTEGER', 'Retard toléré au retour, en minutes (RG-15)'),
    ('rental.late_hour_fraction', '8', 'INTEGER', 'Chaque heure de retard entamée coûte 1/N du prix par jour (RG-15)');
