-- 6.4 Pages ville × catégorie (SEO-20). Tout se règle ici ou depuis l'administration : seuil d'indexation et textes.
INSERT INTO settings (key, value, type, description) VALUES
    ('seo.city_category.min_listings', '3', 'INTEGER', 'Annonces actives minimum pour qu''une page ville × catégorie soit indexée (SEO-20)'),
    ('seo.city_category_rent.title', 'Location {categorie} {lieu} – {site}', 'STRING', 'Titre des pages ville × catégorie en location'),
    ('seo.city_category_rent.description', 'Louez un véhicule de type {categorie} {lieu} : {annonces} à partir de {prix} par jour, auprès d''établissements vérifiés sur {site}.', 'STRING', 'Description des pages ville × catégorie en location'),
    ('seo.city_category_rent.intro', '{annonces} de type {categorie} {lieu}, proposées par {etablissements} sur {site}. Les prix démarrent à {prix} par jour. Réservez en ligne et payez en toute sécurité, ou directement à l''établissement.', 'STRING', 'Texte d''introduction des pages ville × catégorie en location'),
    ('seo.city_category_sale.title', '{categorie} à vendre {lieu} – {site}', 'STRING', 'Titre des pages ville × catégorie en vente'),
    ('seo.city_category_sale.description', 'Achetez un véhicule de type {categorie} {lieu} : {annonces} à partir de {prix}, auprès d''établissements vérifiés sur {site}.', 'STRING', 'Description des pages ville × catégorie en vente'),
    ('seo.city_category_sale.intro', '{annonces} de type {categorie} à vendre {lieu}, proposées par {etablissements} sur {site}. Les prix démarrent à {prix}. Contactez l''établissement, réservez le véhicule et payez en toute sécurité.', 'STRING', 'Texte d''introduction des pages ville × catégorie en vente');
