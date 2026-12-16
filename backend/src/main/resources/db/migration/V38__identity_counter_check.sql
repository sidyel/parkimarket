-- Lot 3, étape 3.15 : au guichet, l'établissement atteste avoir vu les originaux, sans fichier (F-CLI-05, RG-14).
-- L'attestation est une ligne à part : les pièces déposées par le client restent à contrôler par l'administrateur.
ALTER TABLE identity_documents ALTER COLUMN public_id DROP NOT NULL;
ALTER TABLE identity_documents ALTER COLUMN content_type DROP NOT NULL;
ALTER TABLE identity_documents ADD CONSTRAINT ck_identity_documents_file CHECK (
    (public_id IS NOT NULL AND content_type IS NOT NULL)
        OR (public_id IS NULL AND content_type IS NULL AND status = 'VALIDE' AND reviewed_at_parking_id IS NOT NULL));
