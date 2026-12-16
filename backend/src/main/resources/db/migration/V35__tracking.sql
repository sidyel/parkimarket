-- Lot 3, étape 3.14 : mesure d'audience et publicité (MKT-01, MKT-02, MKT-05, MKT-10, MKT-11, 15.6).

-- Les identifiants sont saisis par l'administrateur ; rien n'est chargé tant que le drapeau est coupé et sans accord du visiteur.
INSERT INTO settings (key, value, type, description) VALUES
    ('tracking.google', 'false', 'BOOLEAN', 'Mesure Google (GTM et GA4) : chargée seulement après accord du visiteur (15.6)'),
    ('tracking.meta', 'false', 'BOOLEAN', 'Mesure Meta (Pixel et API Conversions) : chargée seulement après accord du visiteur (15.6)'),
    ('tracking.gtm_id', '', 'STRING', 'Identifiant Google Tag Manager (GTM-XXXXXXX)'),
    ('tracking.ga4_id', '', 'STRING', 'Identifiant de mesure Google Analytics 4 (G-XXXXXXXXXX)'),
    ('tracking.meta_pixel_id', '', 'STRING', 'Identifiant du Pixel Meta');

-- MKT-05 : source et campagne conservées jusqu'à la réservation. MKT-10 : l'événement serveur n'est envoyé que si le
-- client a accepté la publicité, une seule fois par réservation.
ALTER TABLE reservations
    ADD COLUMN utm_source          varchar(100),
    ADD COLUMN utm_campaign        varchar(100),
    ADD COLUMN ads_consent         boolean NOT NULL DEFAULT false,
    ADD COLUMN purchase_tracked_at timestamptz;

CREATE INDEX ix_reservations_untracked ON reservations (status)
    WHERE ads_consent AND purchase_tracked_at IS NULL;
