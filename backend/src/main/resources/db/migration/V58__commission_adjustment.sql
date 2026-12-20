-- RG-21 : la commission suit le montant non remboursé. Après un remboursement décidé par un litige, la commission
-- déjà retenue est ramenée à ce que l'établissement garde : la différence est une ligne d'ajustement négative.
-- La différence devient un crédit de l'établissement (déduit de la dette du litige, ou versé au règlement suivant).
ALTER TABLE commissions DROP CONSTRAINT commissions_amount_check;
ALTER TABLE commissions ADD CONSTRAINT commissions_amount_check CHECK (amount >= 0 OR kind = 'AJUSTEMENT');
ALTER TABLE commissions DROP CONSTRAINT commissions_kind_check;
ALTER TABLE commissions ADD CONSTRAINT commissions_kind_check CHECK (kind IN ('COMMISSION', 'DETTE', 'AJUSTEMENT'));

ALTER TABLE rental_disputes ADD COLUMN commission_credit bigint NOT NULL DEFAULT 0 CHECK (commission_credit >= 0);
