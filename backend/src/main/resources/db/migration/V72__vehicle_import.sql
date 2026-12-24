-- 6.7 Import de véhicules par fichier CSV (F-PRO-16).
INSERT INTO settings (key, value, type, description) VALUES
    ('vehicles.import_max_rows', '500', 'INTEGER', 'Lignes maximum d''un fichier d''import de véhicules (F-PRO-16)');
