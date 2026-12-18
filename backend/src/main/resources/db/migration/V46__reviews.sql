-- Lot 4, étape 4.8 : avis sur une transaction terminée (F-CLI-51, F-ADM-21, RG-40, RG-41).
CREATE TABLE reviews (
    id               uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    author_id        uuid         NOT NULL REFERENCES users (id),
    parking_id       uuid         NOT NULL REFERENCES parkings (id),
    listing_id       uuid         NOT NULL REFERENCES listings (id),
    transaction_type varchar(10)  NOT NULL CHECK (transaction_type IN ('LOCATION', 'VENTE')),
    transaction_id   uuid         NOT NULL,
    rating           smallint     NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment          varchar(1000),
    owner_reply      varchar(1000),
    owner_replied_at timestamptz,
    hidden           boolean      NOT NULL DEFAULT false,
    hidden_reason    varchar(300),
    hidden_by        uuid,
    hidden_at        timestamptz,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    created_by       uuid,
    version          bigint       NOT NULL DEFAULT 0,
    -- RG-40 : un avis par transaction.
    CONSTRAINT uq_review_transaction UNIQUE (author_id, transaction_type, transaction_id),
    CONSTRAINT ck_review_hidden CHECK (NOT hidden OR hidden_reason IS NOT NULL)
);
CREATE INDEX ix_reviews_parking ON reviews (parking_id, created_at DESC) WHERE NOT hidden;
CREATE INDEX ix_reviews_author ON reviews (author_id, created_at DESC);

INSERT INTO settings (key, value, type, description) VALUES
    ('reviews.deadline_days', '30', 'INTEGER', 'Un avis se dépose dans les N jours suivant la fin de la transaction (RG-40)'),
    ('reviews.edit_hours', '48', 'INTEGER', 'Un avis reste modifiable N heures après son dépôt (RG-40)'),
    ('reviews.max_length', '1000', 'INTEGER', 'Longueur maximale du commentaire d''un avis');
