-- 5.14, 8.4, RG-21 : après une absence déclarée, la part gardée reste bloquée pendant un délai de contestation.
ALTER TABLE reservations
    ADD COLUMN no_show_contest_until timestamptz,
    ADD COLUMN no_show_contested_at  timestamptz,
    ADD COLUMN no_show_settled_at    timestamptz,
    ADD COLUMN no_show_decision      varchar(20) CHECK (no_show_decision IN ('CONFIRMEE', 'ANNULEE'));

CREATE INDEX reservations_no_show_due_idx ON reservations (no_show_contest_until)
    WHERE no_show_settled_at IS NULL AND no_show_contested_at IS NULL AND no_show_contest_until IS NOT NULL;

INSERT INTO settings (key, value, type, description) VALUES
    ('rental.no_show_contest_hours', '48', 'INTEGER', 'Heures laissées au client pour contester une absence avant la libération de la part gardée (8.4)');
