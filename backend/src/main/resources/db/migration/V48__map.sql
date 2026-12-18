-- Lot 4, étape 4.10 : carte des établissements (F-CLI-13). Fonds de carte raster Geoapify dans Leaflet.
-- Sans clé, la carte affiche un message et ne contacte aucun serveur de tuiles.
INSERT INTO settings (key, value, type, description) VALUES
    ('map.tile_url', 'https://maps.geoapify.com/v1/tile/osm-bright/{z}/{x}/{y}.png?apiKey={key}', 'STRING', 'Modèle d''adresse des tuiles de la carte ({z}, {x}, {y} et {key})'),
    ('map.api_key', '', 'STRING', 'Clé Geoapify de la carte (publique, limitée aux domaines du site chez Geoapify) ; vide = carte désactivée'),
    ('map.attribution', '© OpenStreetMap contributors, Powered by Geoapify', 'STRING', 'Mention d''attribution affichée sur la carte'),
    ('map.center_lat', '14.7167', 'STRING', 'Latitude du centre de la carte par défaut (Dakar)'),
    ('map.center_lng', '-17.4677', 'STRING', 'Longitude du centre de la carte par défaut (Dakar)');
