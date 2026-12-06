-- Lot 1 : SEC-04 revue. Les échecs de connexion se comptent par couple téléphone et adresse IP ;
-- le compte n'est bloqué pour tous qu'au-delà d'un seuil plus haut.

UPDATE settings SET description = 'Échecs de connexion autorisés par fenêtre, par téléphone et adresse IP'
    WHERE key = 'security.login.max_attempts';
UPDATE settings SET description = 'Fenêtre de limitation par téléphone et adresse IP, en minutes'
    WHERE key = 'security.login.window_minutes';

INSERT INTO settings (key, value, type, description) VALUES
    ('security.login.account_max_failures', '20', 'INTEGER', 'Échecs de connexion autorisés par fenêtre sur un compte, toutes adresses IP confondues'),
    ('security.login.account_window_minutes', '60', 'INTEGER', 'Fenêtre de limitation par compte, en minutes');
