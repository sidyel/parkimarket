-- 5.13 : le barème d'annulation d'une place au mois est lu dans les réglages `cancellation.souple.*` à la création,
-- puis figé sur la réservation (le client l'a vu avant de payer, un changement de réglage ne le touche pas).
-- Vide pour une place à l'heure ou au jour : remboursées à 100 % jusqu'au début.
ALTER TABLE spot_bookings
    ADD COLUMN cancellation_window_hours   integer CHECK (cancellation_window_hours >= 0),
    ADD COLUMN cancellation_before_percent integer CHECK (cancellation_before_percent BETWEEN 0 AND 100),
    ADD COLUMN cancellation_after_percent  integer CHECK (cancellation_after_percent BETWEEN 0 AND 100);
