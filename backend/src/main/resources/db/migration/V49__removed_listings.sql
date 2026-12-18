-- Lot 4, étape 4.11 : annonce retirée (SEO-06). La page reste en ligne ce nombre de jours avec « Plus disponible »
-- (ou « Vendu »), puis répond 410.
INSERT INTO settings (key, value, type, description) VALUES
    ('seo.removed_days', '90', 'INTEGER', 'Jours pendant lesquels la page d''une annonce retirée ou vendue reste en ligne avant de répondre 410 (SEO-06)');
