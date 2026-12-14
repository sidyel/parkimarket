-- Lot 2, étape 2.5 : profil de l'établissement (F-PRO-02) ; NINEA et RCCM facultatifs (F-ADM-11).
ALTER TABLE parkings
    ALTER COLUMN ninea DROP NOT NULL,
    ALTER COLUMN rccm DROP NOT NULL,
    ADD COLUMN logo_public_id        varchar(255),
    ADD COLUMN banner_public_id      varchar(255),
    ADD COLUMN accepts_cash          boolean NOT NULL DEFAULT false,
    ADD COLUMN recheck_requested_at  timestamptz;

CREATE TABLE parking_opening_hours (
    parking_id  uuid     NOT NULL REFERENCES parkings (id) ON DELETE CASCADE,
    day_of_week smallint NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    opens_at    time,
    closes_at   time,
    closed      boolean  NOT NULL,
    PRIMARY KEY (parking_id, day_of_week)
);

CREATE TABLE parking_services (
    parking_id uuid        NOT NULL REFERENCES parkings (id) ON DELETE CASCADE,
    service    varchar(30) NOT NULL,
    PRIMARY KEY (parking_id, service)
);
