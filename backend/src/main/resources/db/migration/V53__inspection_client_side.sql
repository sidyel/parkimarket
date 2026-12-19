-- F-CLI-28 : en signant, le client peut ajouter un commentaire de désaccord et ses propres photos.
ALTER TABLE inspections ADD COLUMN client_comment varchar(1000);

ALTER TABLE inspection_photos ADD COLUMN author varchar(16) NOT NULL DEFAULT 'ETABLISSEMENT';
ALTER TABLE inspection_photos ADD CONSTRAINT ck_inspection_photos_author CHECK (author IN ('ETABLISSEMENT', 'CLIENT'));

INSERT INTO settings (key, value, type, description) VALUES
    ('inspection.client_max_photos', '10', 'INTEGER', 'Photos au plus ajoutées par le client à un état des lieux (F-CLI-28)');
