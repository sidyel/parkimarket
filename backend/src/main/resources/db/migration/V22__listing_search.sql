-- Lot 2, étape 2.8 : recherche publique (F-CLI-11, F-CLI-12, ENF-01).
-- Modèle de lecture : une ligne par annonce visible (RG-04), avec ce que la recherche filtre et affiche.
CREATE VIEW listing_search AS
SELECT l.id,
       l.type,
       l.title,
       l.short_code,
       l.published_at,
       COALESCE(rt.price_per_day, st.price)          AS price,
       rt.chauffeur_price_per_day IS NOT NULL        AS with_chauffeur,
       c.slug                                        AS city_slug,
       c.name                                        AS city_name,
       d.slug                                        AS district_slug,
       d.name                                        AS district_name,
       p.id                                          AS parking_id,
       p.name                                        AS parking_name,
       p.slug                                        AS parking_slug,
       p.verified,
       m.brand_id,
       v.model_id,
       cat.slug                                      AS category_slug,
       v.year,
       v.fuel,
       v.gearbox,
       COALESCE(v.seats, m.seats)                    AS seats,
       v.air_conditioning
FROM listings l
         JOIN visible_listings shown ON shown.id = l.id
         JOIN vehicles v ON v.id = l.vehicle_id
         JOIN parkings p ON p.id = l.parking_id
         JOIN cities c ON c.id = p.city_id
         LEFT JOIN districts d ON d.id = p.district_id
         LEFT JOIN models m ON m.id = v.model_id
         LEFT JOIN categories cat ON cat.id = COALESCE(v.category_id, m.category_id)
         LEFT JOIN rental_terms rt ON rt.listing_id = l.id AND l.type = 'LOCATION'
         LEFT JOIN sale_terms st ON st.listing_id = l.id AND l.type = 'VENTE';

CREATE INDEX ix_listings_published ON listings (type, published_at DESC) WHERE status = 'PUBLIEE';
-- Recherche par mot-clé dans le titre.
CREATE INDEX ix_listings_title_trgm ON listings USING gin (title gin_trgm_ops);

INSERT INTO settings (key, value, type, description) VALUES
    ('search.page_size', '20', 'INTEGER', 'Résultats par page de recherche (F-CLI-12)');
