-- Lot 3, étape 3.7 : annulation et remboursements (9.3, RG-20 à RG-22, F-ADM-36).

ALTER TABLE reservations ADD COLUMN cancelled_by varchar(10) CHECK (cancelled_by IN ('CLIENT', 'PARKING'));

-- L'acompte du mode mixte n'est plus choisi par le client (validé le 16/12/2026).
DELETE FROM settings WHERE key = 'payment.default_deposit_percent';

-- 9.3 : fenêtre (heures avant le début), puis part remboursée avant et après la fenêtre.
INSERT INTO settings (key, value, type, description) VALUES
    ('cancellation.souple.window_hours', '24', 'INTEGER', 'Politique souple : annulation sans perte jusqu''à N heures avant le début (9.3)'),
    ('cancellation.souple.before_percent', '100', 'INTEGER', 'Politique souple : % remboursé avant la fenêtre'),
    ('cancellation.souple.after_percent', '50', 'INTEGER', 'Politique souple : % remboursé après la fenêtre'),
    ('cancellation.moderee.window_hours', '120', 'INTEGER', 'Politique modérée : fenêtre en heures (5 jours)'),
    ('cancellation.moderee.before_percent', '100', 'INTEGER', 'Politique modérée : % remboursé avant la fenêtre'),
    ('cancellation.moderee.after_percent', '50', 'INTEGER', 'Politique modérée : % remboursé après la fenêtre'),
    ('cancellation.stricte.window_hours', '168', 'INTEGER', 'Politique stricte : fenêtre en heures (7 jours)'),
    ('cancellation.stricte.before_percent', '50', 'INTEGER', 'Politique stricte : % remboursé avant la fenêtre'),
    ('cancellation.stricte.after_percent', '0', 'INTEGER', 'Politique stricte : % remboursé après la fenêtre'),
    ('rental.parking_cancellation_alert_count', '3', 'INTEGER', 'Annulations par l''établissement au-delà desquelles l''administrateur est alerté (RG-20)'),
    ('rental.parking_cancellation_alert_days', '30', 'INTEGER', 'Période de comptage des annulations par l''établissement, en jours (RG-20)');
