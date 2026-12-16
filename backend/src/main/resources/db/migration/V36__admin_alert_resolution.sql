-- F-ADM-02, 8.4 : traitement d'une alerte par l'administrateur, avec sa note et, le cas échéant, sa décision.
ALTER TABLE admin_alerts
    ADD COLUMN resolution_note     varchar(1000),
    ADD COLUMN resolution_decision varchar(40);

-- 8.4 : encaissement contesté que l'administrateur juge non reçu. Il ne compte plus dans les sommes reçues.
ALTER TABLE payments ADD COLUMN receipt_rejected_at timestamptz;
