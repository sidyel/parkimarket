-- Lot 6, étape 6.2 : suppression du compte (F-CLI-06). Le numéro d'un compte supprimé est remplacé par un
-- identifiant anonyme qui n'a pas la forme d'un numéro : le vrai numéro redevient libre, l'historique reste lié au compte.
ALTER TABLE users DROP CONSTRAINT ck_users_phone_e164;
ALTER TABLE users ADD CONSTRAINT ck_users_phone_e164
    CHECK (status = 'SUPPRIME' OR phone ~ '^\+[1-9][0-9]{6,14}$');
