-- Lot 2, étape 2.10 : accueil (F-CLI-10).
INSERT INTO settings (key, value, type, description) VALUES
    ('home.featured_count', '8', 'INTEGER', 'Annonces à la une sur l''accueil (les plus récentes tant que les mises en avant sont désactivées)'),
    ('home.parkings_count', '6', 'INTEGER', 'Établissements populaires sur l''accueil'),
    ('home.cities_count', '8', 'INTEGER', 'Villes proposées dans les liens de bas de page (SEO-22)');
