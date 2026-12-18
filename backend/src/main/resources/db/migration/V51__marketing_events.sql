-- Étape 4.13 : MKT-10, MKT-11. Événements `AddToWishlist` et `Lead` envoyés à l'API Conversions avec le même event_id que
-- le Pixel. Une ligne n'existe que si le visiteur a accepté la publicité ; seul un identifiant haché part chez Meta.
CREATE TABLE marketing_events (
    event_id   varchar(80) PRIMARY KEY,
    name       varchar(20) NOT NULL CHECK (name IN ('AddToWishlist', 'Lead')),
    user_id    uuid        NOT NULL REFERENCES users (id),
    created_at timestamptz NOT NULL,
    sent_at    timestamptz
);

CREATE INDEX ix_marketing_events_pending ON marketing_events (created_at) WHERE sent_at IS NULL;
