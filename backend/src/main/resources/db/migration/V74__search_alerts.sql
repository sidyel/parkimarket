-- 6.9 Alertes de recherche (F-CLI-17) : une recherche enregistrée par le client, au plus 10 (réglage), et un seul
-- message groupé par jour. Le jeton sert au lien « arrêter cette alerte », sans connexion.
CREATE TABLE search_alerts (
    id         uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid         NOT NULL REFERENCES users (id),
    name       varchar(80),
    criteria   jsonb        NOT NULL,
    stop_token varchar(64)  NOT NULL UNIQUE,
    created_at timestamptz  NOT NULL DEFAULT now(),
    -- Les annonces publiées après cet instant n'ont pas encore été proposées.
    checked_at timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ix_search_alerts_user ON search_alerts (user_id);

CREATE TABLE search_alert_sends (
    user_id  uuid PRIMARY KEY REFERENCES users (id),
    last_day date NOT NULL
);

INSERT INTO settings (key, value, type, description) VALUES
    ('alerts.max_per_client', '10', 'INTEGER', 'Alertes de recherche au plus par client (F-CLI-17)'),
    ('alerts.send_hour', '8', 'INTEGER', 'Heure de Dakar à partir de laquelle le message groupé du jour peut partir (F-CLI-17)'),
    ('alerts.max_listed', '5', 'INTEGER', 'Annonces citées par le message groupé (F-CLI-17)');
