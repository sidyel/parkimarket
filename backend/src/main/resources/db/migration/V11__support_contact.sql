-- F-ADM-10 : contact de l'assistance indiqué dans le message de suspension. Vide tant que
-- l'administrateur n'a rien renseigné : le message part alors sans coordonnées.
INSERT INTO settings (key, value, type, description) VALUES
    ('support.email', '', 'STRING', 'Adresse e-mail de l''assistance'),
    ('support.phone', '', 'STRING', 'Numéro de téléphone de l''assistance');
