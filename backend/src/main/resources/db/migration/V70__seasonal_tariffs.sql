-- 6.5 Tarifs saisonniers (F-PRO-23, RG-13) : un prix par jour différent sur une période (Magal, Tabaski, vacances).
-- Les dates sont des dates de Dakar, bornes comprises. Deux périodes d'une même annonce ne se chevauchent jamais.
CREATE TABLE listing_seasons (
    listing_id    uuid        NOT NULL REFERENCES listings (id) ON DELETE CASCADE,
    position      integer     NOT NULL,
    name          varchar(60),
    starts_on     date        NOT NULL,
    ends_on       date        NOT NULL,
    price_per_day bigint      NOT NULL CHECK (price_per_day > 0),
    PRIMARY KEY (listing_id, position),
    CONSTRAINT ck_listing_seasons_period CHECK (ends_on >= starts_on),
    CONSTRAINT ex_listing_seasons_overlap
        EXCLUDE USING gist (listing_id WITH =, daterange(starts_on, ends_on, '[]') WITH &&)
);

-- Tarif figé à la réservation (prix par jour, forfaits, chauffeur, périodes de saison) : un changement ultérieur de
-- l'annonce ne touche jamais une réservation existante, et une prolongation (F-CLI-27) se calcule avec ces prix.
ALTER TABLE reservations ADD COLUMN tariff_snapshot text;

INSERT INTO settings (key, value, type, description) VALUES
    ('listings.max_seasons', '12', 'INTEGER', 'Périodes de tarif saisonnier par annonce (F-PRO-23)');
