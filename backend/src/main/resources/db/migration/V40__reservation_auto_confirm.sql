-- F-PRO-05, 9.6 : confirmation automatique ou manuelle, figée sur la réservation. Elle était relue au moment du
-- paiement : changer la politique entre la réservation et le paiement changeait le sort de la réservation.
ALTER TABLE reservations ADD COLUMN auto_confirm boolean;

-- Les réservations existantes prennent la valeur en vigueur au moment de cette migration.
UPDATE reservations r
SET auto_confirm = coalesce(
    (SELECT p.auto_confirm FROM rental_policies p WHERE p.parking_id = r.parking_id),
    (SELECT value::boolean FROM settings WHERE key = 'rental.default_auto_confirm'));
