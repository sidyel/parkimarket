-- 6.8 Statistiques (F-PRO-65) : vues d'une annonce par jour, sans aucune donnée personnelle (ni adresse IP, ni
-- identifiant de visiteur, ni agent) : seulement un compteur par annonce et par jour.
CREATE TABLE listing_view_days (
    listing_id uuid    NOT NULL REFERENCES listings (id) ON DELETE CASCADE,
    day        date    NOT NULL,
    views      integer NOT NULL DEFAULT 0 CHECK (views >= 0),
    PRIMARY KEY (listing_id, day)
);

INSERT INTO settings (key, value, type, description) VALUES
    ('stats.bot_user_agents',
     '["bot","crawl","spider","slurp","facebookexternalhit","facebot","whatsapp","telegram","preview","headless","lighthouse","curl","wget","python-requests","okhttp","go-http-client","monitor","uptime"]',
     'JSON', 'Morceaux d''agent navigateur des robots connus : leurs visites ne sont pas comptées (F-PRO-65)'),
    ('stats.top_vehicles', '10', 'INTEGER', 'Nombre de véhicules les plus loués montrés dans les statistiques (F-PRO-65)'),
    ('stats.max_days', '366', 'INTEGER', 'Durée maximale d''une période de statistiques, en jours (F-PRO-65)');
