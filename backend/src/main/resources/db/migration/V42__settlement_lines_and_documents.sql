-- F-ADM-33, F-PRO-63 : la fiche d'un règlement montre ce qu'il a soldé et ses justificatifs.
-- Les lignes sont écrites à l'enregistrement : reversements et commissions perdent leur settlement_id quand un
-- règlement inverse les rouvre, la fiche, elle, ne doit pas se vider.
CREATE TABLE settlement_lines (
    id               uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    settlement_id    uuid        NOT NULL REFERENCES settlements (id),
    kind             varchar(12) NOT NULL CHECK (kind IN ('REVERSEMENT', 'COMMISSION')),
    transaction_type varchar(20) NOT NULL,
    transaction_id   uuid        NOT NULL,
    amount           bigint      NOT NULL CHECK (amount >= 0)
);

CREATE INDEX ix_settlement_lines ON settlement_lines (settlement_id);

INSERT INTO settlement_lines (settlement_id, kind, transaction_type, transaction_id, amount)
SELECT settlement_id, 'REVERSEMENT', transaction_type, transaction_id, amount
FROM payouts WHERE settlement_id IS NOT NULL;

INSERT INTO settlement_lines (settlement_id, kind, transaction_type, transaction_id, amount)
SELECT settlement_id, 'COMMISSION', transaction_type, transaction_id, amount
FROM commissions WHERE settlement_id IS NOT NULL;

-- Justificatifs, fichiers privés. À part de `settlements`, qui ne se modifie jamais : on peut en ajouter après coup.
CREATE TABLE settlement_documents (
    id            uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    settlement_id uuid         NOT NULL REFERENCES settlements (id),
    public_id     varchar(255) NOT NULL,
    content_type  varchar(40)  NOT NULL,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    created_by    uuid
);

CREATE INDEX ix_settlement_documents ON settlement_documents (settlement_id);
