-- F-PRO-35 : réservation créée au guichet par l'établissement ; F-CLI-43, F-PRO-36 : QR code de la location.
ALTER TABLE reservations
    ADD COLUMN counter_by uuid REFERENCES users (id),
    ADD COLUMN qr_token   varchar(64);
CREATE UNIQUE INDEX uq_reservations_qr_token ON reservations (qr_token) WHERE qr_token IS NOT NULL;
