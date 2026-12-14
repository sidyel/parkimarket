-- Lot 2 : corrections des référentiels après relecture (F-ADM-23). Les ajouts déjà faits par
-- l'écran d'administration sont conservés (ON CONFLICT DO NOTHING).

INSERT INTO categories (name, slug, position) VALUES
    ('Berline', 'berline', 0),
    ('Pick-up', 'pick-up', 0)
ON CONFLICT DO NOTHING;

UPDATE categories c SET position = v.position, updated_at = now()
FROM (VALUES ('Citadine', 1), ('Berline', 2), ('SUV', 3), ('4x4', 4), ('Pick-up', 5),
             ('Utilitaire', 6), ('Minibus', 7), ('Luxe', 8)) AS v (name, position)
WHERE c.name = v.name AND c.deleted_at IS NULL;

UPDATE models m SET category_id = c.id, updated_at = now()
FROM brands b, categories c, (VALUES
    ('Toyota', 'Camry'),
    ('Toyota', 'Avensis'),
    ('Toyota', 'Corolla'),
    ('Volkswagen', 'Passat'),
    ('Hyundai', 'Elantra'),
    ('Hyundai', 'Accent'),
    ('Kia', 'Cerato'),
    ('Nissan', 'Sunny'),
    ('Peugeot', '301'),
    ('Peugeot', '308'),
    ('Renault', 'Logan'),
    ('Renault', 'Symbol'),
    ('Ford', 'Focus'),
    ('Dacia', 'Logan MCV')
) AS v (brand, model)
WHERE m.brand_id = b.id AND b.name = v.brand AND m.name = v.model AND m.deleted_at IS NULL
  AND c.name = 'Berline' AND c.deleted_at IS NULL;

UPDATE models m SET category_id = c.id, updated_at = now()
FROM brands b, categories c, (VALUES
    ('Toyota', 'Hilux'),
    ('Mitsubishi', 'L200'),
    ('Nissan', 'Navara'),
    ('Ford', 'Ranger')
) AS v (brand, model)
WHERE m.brand_id = b.id AND b.name = v.brand AND m.name = v.model AND m.deleted_at IS NULL
  AND c.name = 'Pick-up' AND c.deleted_at IS NULL;

UPDATE models m SET name = 'Duster', updated_at = now()
FROM brands b
WHERE m.brand_id = b.id AND b.name = 'Dacia' AND m.name = 'Duster Stepway' AND m.deleted_at IS NULL
  AND NOT EXISTS (SELECT 1 FROM models o WHERE o.brand_id = b.id AND o.name = 'Duster' AND o.deleted_at IS NULL);

INSERT INTO brands (name) VALUES
    ('Honda'),
    ('Isuzu'),
    ('Audi'),
    ('Jeep'),
    ('Chevrolet')
ON CONFLICT DO NOTHING;

INSERT INTO models (brand_id, category_id, name)
SELECT b.id, c.id, v.name FROM (VALUES
    ('Toyota', 'Pick-up', 'Land Cruiser Pick-up'),
    ('Honda', 'SUV', 'CR-V'),
    ('Honda', 'Berline', 'Accord'),
    ('Honda', 'Berline', 'Civic'),
    ('Isuzu', 'Pick-up', 'D-Max'),
    ('Audi', 'Luxe', 'A4'),
    ('Audi', 'Luxe', 'Q5'),
    ('Audi', 'Luxe', 'Q7'),
    ('Jeep', '4x4', 'Wrangler'),
    ('Jeep', '4x4', 'Grand Cherokee'),
    ('Chevrolet', 'SUV', 'Captiva')
) AS v (brand, category, name)
JOIN brands b ON b.name = v.brand AND b.deleted_at IS NULL
JOIN categories c ON c.name = v.category AND c.deleted_at IS NULL
ON CONFLICT DO NOTHING;

-- La climatisation est une colonne du véhicule, le siège enfant une option payante (F-CLI-21).
UPDATE equipment SET deleted_at = now(), updated_at = now()
WHERE name IN ('Climatisation', 'Siège enfant') AND deleted_at IS NULL;

INSERT INTO cities (name, slug, region) VALUES
    ('Diass', 'diass', 'Thiès'),
    ('Joal-Fadiouth', 'joal-fadiouth', 'Thiès'),
    ('Ourossogui', 'ourossogui', 'Matam')
ON CONFLICT DO NOTHING;

-- Yeumbeul relève de Keur Massar.
UPDATE districts d SET city_id = k.id, updated_at = now()
FROM cities p, cities k
WHERE d.city_id = p.id AND p.name = 'Pikine' AND d.name = 'Yeumbeul' AND d.deleted_at IS NULL
  AND k.name = 'Keur Massar' AND k.deleted_at IS NULL;

INSERT INTO districts (city_id, name, slug)
SELECT c.id, v.name, v.slug FROM (VALUES
    ('Dakar', 'Ouest Foire', 'ouest-foire'),
    ('Dakar', 'Sicap Liberté', 'sicap-liberte'),
    ('Dakar', 'Dieuppeul', 'dieuppeul'),
    ('Dakar', 'Sicap Amitié', 'sicap-amitie'),
    ('Dakar', 'Castors', 'castors'),
    ('Dakar', 'Colobane', 'colobane'),
    ('Dakar', 'Fass', 'fass'),
    ('Dakar', 'Gueule Tapée', 'gueule-tapee'),
    ('Dakar', 'Cambérène', 'camberene'),
    ('Dakar', 'Cité Keur Gorgui', 'cite-keur-gorgui'),
    ('Dakar', 'Maristes', 'maristes'),
    ('Dakar', 'Zone de Captage', 'zone-de-captage'),
    ('Dakar', 'Biscuiterie', 'biscuiterie'),
    ('Pikine', 'Dalifort', 'dalifort'),
    ('Keur Massar', 'Malika', 'malika'),
    ('Diass', 'Aéroport AIBD', 'aeroport-aibd')
) AS v (city, name, slug)
JOIN cities c ON c.name = v.city AND c.deleted_at IS NULL
ON CONFLICT DO NOTHING;
