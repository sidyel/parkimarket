-- Lot 1 : SEC-04, limitation globale des requêtes de l'API par adresse IP.
INSERT INTO settings (key, value, type, description) VALUES
    ('security.requests.max_per_minute', '100', 'INTEGER', 'Requêtes de l''API autorisées par minute et par adresse IP');
