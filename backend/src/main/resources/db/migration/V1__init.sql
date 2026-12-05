-- Lot 0 : socle (cahier des charges 9.7 et 10).

-- Nécessaires aux contraintes d'exclusion (10.6) et à la recherche texte.
CREATE EXTENSION IF NOT EXISTS btree_gist;
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- Paramètres modifiables par l'administrateur, dont les drapeaux de fonctionnalités (9.7).
CREATE TABLE settings (
    id          uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    key         varchar(150) NOT NULL,
    value       text         NOT NULL,
    type        varchar(20)  NOT NULL,
    description text,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now(),
    created_by  uuid,
    version     bigint       NOT NULL DEFAULT 0,
    CONSTRAINT uq_settings_key UNIQUE (key),
    CONSTRAINT ck_settings_type CHECK (type IN ('BOOLEAN', 'INTEGER', 'DECIMAL', 'STRING', 'JSON'))
);

-- Journal des actions sensibles (F-ADM-53, SEC-10).
CREATE TABLE audit_logs (
    id          uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id    uuid,
    action      varchar(100) NOT NULL,
    entity_type varchar(100) NOT NULL,
    entity_id   uuid,
    before      jsonb,
    after       jsonb,
    ip          varchar(45),
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now(),
    created_by  uuid,
    version     bigint       NOT NULL DEFAULT 0
);

CREATE INDEX ix_audit_logs_entity ON audit_logs (entity_type, entity_id);
CREATE INDEX ix_audit_logs_actor ON audit_logs (actor_id);
CREATE INDEX ix_audit_logs_created_at ON audit_logs (created_at);

-- État des modules au lancement (9.7). « tenders » et « imports » seront activés aux lots 7 et 8.
INSERT INTO settings (key, value, type, description) VALUES
    ('feature.subscriptions.enabled', 'false', 'BOOLEAN', 'Abonnements des établissements'),
    ('feature.promotions.enabled', 'false', 'BOOLEAN', 'Mises en avant payantes'),
    ('feature.tenders.enabled', 'false', 'BOOLEAN', 'Appels d''offres'),
    ('feature.imports.enabled', 'false', 'BOOLEAN', 'Vente internationale'),
    ('feature.payment.secure.enabled', 'true', 'BOOLEAN', 'Paiement sécurisé'),
    ('feature.payment.direct.enabled', 'true', 'BOOLEAN', 'Paiement direct');
