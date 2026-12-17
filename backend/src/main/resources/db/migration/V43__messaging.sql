-- Lot 4, étape 4.2 : messagerie (F-CLI-30, F-CLI-52, SEC-09, 13.2).
-- Une seule conversation par client et par établissement ; chaque message garde l'annonce ou la réservation dont il parle.
CREATE TABLE conversations (
    id                 uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    parking_id         uuid        NOT NULL REFERENCES parkings (id),
    client_id          uuid        NOT NULL REFERENCES users (id),
    last_message_at    timestamptz,
    -- SMS « nouveau message » déjà envoyé pour la série de messages non lus en cours (une fois par série).
    client_sms_sent_at timestamptz,
    staff_sms_sent_at  timestamptz,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    created_by         uuid,
    version            bigint      NOT NULL DEFAULT 0,
    CONSTRAINT uq_conversations_pair UNIQUE (parking_id, client_id)
);
CREATE INDEX ix_conversations_client ON conversations (client_id, last_message_at DESC);
CREATE INDEX ix_conversations_parking ON conversations (parking_id, last_message_at DESC);

CREATE TABLE messages (
    id              uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id uuid         NOT NULL REFERENCES conversations (id),
    sender_id       uuid         NOT NULL REFERENCES users (id),
    sender_side     varchar(10)  NOT NULL CHECK (sender_side IN ('CLIENT', 'STAFF')),
    -- Texte original, conservé pour les litiges : le masquage des coordonnées se fait à l'affichage.
    body            text         NOT NULL DEFAULT '',
    listing_id      uuid         REFERENCES listings (id),
    reservation_id  uuid         REFERENCES reservations (id),
    attachment_id   varchar(255),
    attachment_name varchar(120),
    attachment_type varchar(60),
    read_at         timestamptz,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    created_by      uuid,
    version         bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_messages_not_empty CHECK (body <> '' OR attachment_id IS NOT NULL)
);
CREATE INDEX ix_messages_conversation ON messages (conversation_id, created_at);
CREATE INDEX ix_messages_unread ON messages (conversation_id, sender_side) WHERE read_at IS NULL;
CREATE INDEX ix_messages_sender_recent ON messages (sender_id, created_at);

INSERT INTO settings (key, value, type, description) VALUES
    ('messaging.sms_delay_minutes', '60', 'INTEGER', 'SMS « nouveau message » si le message reste non lu N minutes, une fois par série (13.2)'),
    ('messaging.attachment_max_bytes', '5242880', 'INTEGER', 'Taille maximale d''une pièce jointe de message, en octets (F-CLI-52)'),
    ('messaging.max_length', '2000', 'INTEGER', 'Longueur maximale d''un message, en caractères (SEC-09)'),
    ('messaging.max_per_minute', '20', 'INTEGER', 'Messages qu''un compte peut envoyer par minute (SEC-04)');
