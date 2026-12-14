-- Décision du 14/12/2026 : la base garde l'identifiant d'un fichier, jamais son adresse. Les photos
-- de profil, déposées jusqu'ici sur le disque de développement, sont à redéposer.
ALTER TABLE users ADD COLUMN avatar_public_id varchar(200);
ALTER TABLE users DROP COLUMN avatar_url;
