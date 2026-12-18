-- Lot 4, étape 4.13 : décision de l'administrateur sur un signalement (F-ADM-22).
ALTER TABLE reports ADD COLUMN decision varchar(10) CHECK (decision IN ('CLASSER', 'AVERTIR', 'SUSPENDRE'));
