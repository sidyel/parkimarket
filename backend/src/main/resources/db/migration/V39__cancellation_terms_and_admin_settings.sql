-- Lot 3, étape 3.16.
-- 9.3 : le barème d'annulation est figé sur la réservation, comme les montants et le taux de commission.
-- Un changement de politique par l'établissement, ou de réglage par l'administrateur, ne vaut que pour la suite.
ALTER TABLE reservations
    ADD COLUMN cancellation_window_hours   integer CHECK (cancellation_window_hours >= 0),
    ADD COLUMN cancellation_before_percent integer CHECK (cancellation_before_percent BETWEEN 0 AND 100),
    ADD COLUMN cancellation_after_percent  integer CHECK (cancellation_after_percent BETWEEN 0 AND 100);

-- Les réservations existantes gardent le barème en vigueur au moment de cette migration.
UPDATE reservations r
SET cancellation_window_hours = w.value::integer,
    cancellation_before_percent = b.value::integer,
    cancellation_after_percent = a.value::integer
FROM (
    SELECT res.id,
           lower(coalesce(p.cancellation_policy, d.value)) AS policy
    FROM reservations res
    LEFT JOIN rental_policies p ON p.parking_id = res.parking_id
    CROSS JOIN (SELECT value FROM settings WHERE key = 'rental.default_cancellation_policy') d
) c
JOIN settings w ON w.key = 'cancellation.' || c.policy || '.window_hours'
JOIN settings b ON b.key = 'cancellation.' || c.policy || '.before_percent'
JOIN settings a ON a.key = 'cancellation.' || c.policy || '.after_percent'
WHERE r.id = c.id;

-- F-ADM-50 : les réglages cités par le cahier et encore absents. Valeurs initiales de RG-30 et F-ADM-35 ;
-- les ventes (lot 4) et le blocage pour dette (lot 5) les liront.
INSERT INTO settings (key, value, type, description) VALUES
    ('sale.hold_hours', '72', 'INTEGER', 'Durée de blocage d''un véhicule réservé à l''achat, en heures (RG-30)'),
    ('sale.max_hold_hours', '168', 'INTEGER', 'Durée de blocage maximale qu''un établissement peut choisir, en heures (RG-30)'),
    ('finance.cash_debt_max_amount', '200000', 'INTEGER', 'Dette de commissions au-delà de laquelle le paiement direct est coupé, en FCFA (F-ADM-35)'),
    ('finance.cash_debt_max_days', '30', 'INTEGER', 'Ancienneté de dette au-delà de laquelle le paiement direct est coupé, en jours (F-ADM-35)');
