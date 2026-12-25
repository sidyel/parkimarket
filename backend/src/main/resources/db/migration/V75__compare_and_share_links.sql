-- 6.10 Comparateur (F-CLI-18) et liens UTM (MKT-15) : tout ce qui se règle vient des réglages.
INSERT INTO settings (key, value, type, description) VALUES
    ('compare.max_vehicles', '3', 'INTEGER', 'Nombre maximal de véhicules comparés côte à côte (F-CLI-18)'),
    ('marketing.utm_channels',
     '["facebook|social|Facebook","instagram|social|Instagram","whatsapp|status|Statut WhatsApp"]',
     'JSON', 'Canaux des liens à copier dans l''espace établissement, au format « source|support|libellé » (MKT-15)'),
    ('marketing.utm_campaign_prefix', 'annonce', 'STRING', 'Début du nom de campagne des liens à copier ; le code de l''annonce le complète (MKT-15)');
