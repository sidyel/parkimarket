-- Lot 2, étape 2.11 : référencement (SEO-03). Modèles à variables {titre}, {ville}, {prix}, etc.,
-- modifiables par l'administrateur ; l'adresse du site est à renseigner en production.
INSERT INTO settings (key, value, type, description) VALUES
    ('seo.site_url', 'http://localhost:4200', 'STRING', 'Adresse publique du site, sans « / » final (canonical, sitemap)'),
    ('seo.site_name', 'ParkiMarket', 'STRING', 'Nom du site dans les titres et les partages'),
    ('seo.home.title', 'ParkiMarket – Louer ou acheter un véhicule au Sénégal', 'STRING', 'Titre de l''accueil'),
    ('seo.home.description', 'Louez ou achetez un véhicule auprès d''établissements vérifiés au Sénégal. Payez en ligne en toute sécurité, ou directement sur place.', 'STRING', 'Description de l''accueil'),
    ('seo.search_rent.title', 'Location de voiture{lieu} – {site}', 'STRING', 'Titre des recherches de location'),
    ('seo.search_rent.description', 'Louez une voiture{lieu} auprès d''établissements vérifiés. {nombre} sur {site}.', 'STRING', 'Description des recherches de location'),
    ('seo.search_sale.title', 'Voiture à vendre{lieu} – {site}', 'STRING', 'Titre des recherches de vente'),
    ('seo.search_sale.description', 'Achetez une voiture{lieu} auprès d''établissements vérifiés. {nombre} sur {site}.', 'STRING', 'Description des recherches de vente'),
    ('seo.listing_rent.title', '{titre} à louer à {ville} dès {prix} par jour – {site}', 'STRING', 'Titre des fiches de location'),
    ('seo.listing_rent.description', 'Louez {titre} à {ville} auprès de {etablissement}, dès {prix} par jour. Réservation sur {site}.', 'STRING', 'Description des fiches de location'),
    ('seo.listing_sale.title', '{titre} à vendre à {ville} – {prix} – {site}', 'STRING', 'Titre des fiches de vente'),
    ('seo.listing_sale.description', '{titre} à vendre à {ville} par {etablissement}, {prix}. Annonce vérifiée sur {site}.', 'STRING', 'Description des fiches de vente'),
    ('seo.parking.title', '{etablissement} à {ville} – {site}', 'STRING', 'Titre des pages d''établissement'),
    ('seo.parking.description', '{etablissement} à {ville} : véhicules à louer et à vendre sur {site}.', 'STRING', 'Description des pages d''établissement');
