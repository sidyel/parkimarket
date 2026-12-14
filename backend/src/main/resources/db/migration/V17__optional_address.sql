-- Règle de simplicité (CLAUDE.md) : l'adresse d'un établissement est facultative.
ALTER TABLE parkings
    ALTER COLUMN address DROP NOT NULL;
