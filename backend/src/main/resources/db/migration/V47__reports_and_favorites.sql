-- Lot 4, étape 4.9 : signalements (F-CLI-53, F-ADM-22) et favoris (F-CLI-16).
CREATE TABLE reports (
    id            uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id   uuid         NOT NULL REFERENCES users (id),
    target_type   varchar(12)  NOT NULL CHECK (target_type IN ('ANNONCE', 'PARKING', 'AVIS', 'MESSAGE', 'UTILISATEUR')),
    target_id     uuid         NOT NULL,
    reason        varchar(20)  NOT NULL CHECK (reason IN ('FRAUDE', 'CONTENU_INEXACT', 'ABUS', 'AUTRE')),
    details       varchar(500),
    status        varchar(10)  NOT NULL DEFAULT 'OUVERT' CHECK (status IN ('OUVERT', 'TRAITE')),
    handled_by    uuid,
    handled_note  varchar(500),
    handled_at    timestamptz,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now(),
    created_by    uuid,
    version       bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_report_handled CHECK (status = 'OUVERT' OR (handled_by IS NOT NULL AND handled_at IS NOT NULL))
);
-- Un seul signalement ouvert par personne et par cible : le répéter ne change rien.
CREATE UNIQUE INDEX uq_report_open ON reports (reporter_id, target_type, target_id) WHERE status = 'OUVERT';
CREATE INDEX ix_reports_status ON reports (status, created_at DESC);

CREATE TABLE favorites (
    id          uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     uuid         NOT NULL REFERENCES users (id),
    listing_id  uuid         NOT NULL REFERENCES listings (id),
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now(),
    created_by  uuid,
    version     bigint       NOT NULL DEFAULT 0,
    CONSTRAINT uq_favorite UNIQUE (user_id, listing_id)
);
CREATE INDEX ix_favorites_user ON favorites (user_id, created_at DESC);

INSERT INTO settings (key, value, type, description) VALUES
    ('reports.rate_limit_per_day', '20', 'INTEGER', 'Nombre maximal de signalements par personne et par jour');
