-- Lot 6, étape 6.1 : pages de contenu (F-ADM-51, SEO-21) et version des CGU acceptée à l'inscription (F-CLI-01).
CREATE TABLE content_pages (
    id           uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    slug         varchar(80)  NOT NULL,
    kind         varchar(10)  NOT NULL CHECK (kind IN ('LEGAL', 'INFO', 'GUIDE')),
    title        varchar(160) NOT NULL,
    body         text         NOT NULL DEFAULT '',
    published    boolean      NOT NULL DEFAULT false,
    published_at timestamptz,
    revision     integer      NOT NULL DEFAULT 1,
    created_at   timestamptz  NOT NULL DEFAULT now(),
    updated_at   timestamptz  NOT NULL DEFAULT now(),
    created_by   uuid,
    version      bigint       NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_content_pages_slug ON content_pages (slug);

-- Chaque version enregistrée est conservée : on peut prouver ce qu'un utilisateur a accepté.
CREATE TABLE content_page_revisions (
    id         uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    page_id    uuid         NOT NULL REFERENCES content_pages (id),
    revision   integer      NOT NULL,
    title      varchar(160) NOT NULL,
    body       text         NOT NULL,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    created_by uuid,
    version    bigint       NOT NULL DEFAULT 0,
    UNIQUE (page_id, revision)
);

-- Les six pages du cahier des charges, en brouillon : le juriste fournit les vrais textes avant le lancement.
INSERT INTO content_pages (slug, kind, title, body) VALUES
    ('cgu', 'LEGAL', 'Conditions générales d''utilisation', 'Texte provisoire : à remplacer par les conditions générales d''utilisation validées.'),
    ('cgv', 'LEGAL', 'Conditions générales de vente', 'Texte provisoire : à remplacer par les conditions générales de vente validées.'),
    ('confidentialite', 'LEGAL', 'Politique de confidentialité', 'Texte provisoire : à remplacer par la politique de confidentialité validée.'),
    ('faq', 'INFO', 'Questions fréquentes', 'Texte provisoire : questions fréquentes à rédiger.'),
    ('a-propos', 'INFO', 'À propos de ParkiMarket', 'Texte provisoire : présentation de ParkiMarket à rédiger.'),
    ('contact', 'INFO', 'Nous contacter', 'Texte provisoire : coordonnées à renseigner.');
INSERT INTO content_page_revisions (page_id, revision, title, body)
    SELECT id, 1, title, body FROM content_pages;

ALTER TABLE pending_registrations ADD COLUMN terms_revision integer;
ALTER TABLE users ADD COLUMN terms_revision integer;
ALTER TABLE users ADD COLUMN terms_accepted_at timestamptz;

INSERT INTO settings (key, value, type, description) VALUES
    ('seo.content.title', '{titre} – {site}', 'STRING', 'Titre des pages de contenu et des guides'),
    ('seo.content.description', '{extrait}', 'STRING', 'Description des pages de contenu et des guides');
