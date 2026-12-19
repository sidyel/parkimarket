-- 8.2, F-PRO-32, F-PRO-33 : la caution est encaissée et rendue par l'établissement ; la plateforme n'enregistre que
-- son montant, son encaissement et sa restitution. Jamais dans la commission.
ALTER TABLE reservations ADD COLUMN deposit_received_at timestamptz;
ALTER TABLE reservations ADD COLUMN deposit_settled_at timestamptz;
ALTER TABLE reservations ADD COLUMN deposit_withheld bigint NOT NULL DEFAULT 0 CHECK (deposit_withheld >= 0);
ALTER TABLE reservations ADD CONSTRAINT ck_reservations_deposit_withheld CHECK (deposit_withheld <= deposit_amount);
