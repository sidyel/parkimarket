-- Exécuté une seule fois, à la création du volume PostgreSQL.
-- Les migrations Flyway les recréent aussi (CREATE EXTENSION IF NOT EXISTS), pour la production.
CREATE EXTENSION IF NOT EXISTS btree_gist;
CREATE EXTENSION IF NOT EXISTS pg_trgm;
