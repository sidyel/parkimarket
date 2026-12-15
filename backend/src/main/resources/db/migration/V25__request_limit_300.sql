-- Limite de requêtes par minute et par adresse (SEC-04) portée de 100 à 300 : plusieurs personnes derrière
-- une même adresse (réseau mobile) ne doivent pas être refusées. Une valeur déjà changée par l'administrateur
-- est conservée.
UPDATE settings SET value = '300' WHERE key = 'security.requests.max_per_minute' AND value = '100';
