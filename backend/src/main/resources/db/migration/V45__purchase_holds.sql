-- Lot 4, étapes 4.4 à 4.6 : blocage d'achat, conclusion de la vente, fonds (F-CLI-33 à F-CLI-35, F-PRO-41, F-PRO-42,
-- RG-30 à RG-33, 8.7).
CREATE TABLE purchase_holds (
    id                           uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    client_id                    uuid        NOT NULL REFERENCES users (id),
    listing_id                   uuid        NOT NULL REFERENCES listings (id),
    parking_id                   uuid        NOT NULL REFERENCES parkings (id),
    vehicle_id                   uuid        NOT NULL REFERENCES vehicles (id),
    status                       varchar(20) NOT NULL CHECK (status IN
                                 ('ACOMPTE_EN_ATTENTE', 'BLOQUEE', 'CONCLUE', 'EXPIREE', 'ANNULEE')),
    listed_price                 bigint      NOT NULL CHECK (listed_price > 0),
    -- Prix du blocage : l'offre acceptée si elle est encore valable, sinon le prix affiché.
    price                        bigint      NOT NULL CHECK (price > 0),
    offer_id                     uuid        REFERENCES price_offers (id),
    deposit_amount               bigint      NOT NULL DEFAULT 0 CHECK (deposit_amount >= 0),
    -- Taux et plafond figés à la création (8.2).
    commission_rate_id           uuid,
    commission_rate_bp           integer     NOT NULL,
    commission_cap               bigint,
    terms_accepted_at            timestamptz,
    payment_expires_at           timestamptz,
    blocked_at                   timestamptz,
    -- Heure limite du blocage, enregistrée à l'instant où il commence.
    expires_at                   timestamptz,
    reminded_at                  timestamptz,
    final_price                  bigint,
    balance_mode                 varchar(8) CHECK (balance_mode IN ('EN_LIGNE', 'DIRECT', 'AUCUN')),
    balance_amount               bigint,
    balance_paid_at              timestamptz,
    concluded_at                 timestamptz,
    client_confirmation_deadline timestamptz,
    handover_declared_at         timestamptz,
    release_at                   timestamptz,
    keys_confirmed_at            timestamptz,
    disputed_at                  timestamptz,
    dispute_reason               varchar(300),
    funds_released_at            timestamptz,
    -- Désistement : qui l'a déclaré, délai de contestation, sort de l'acompte (RG-31).
    desist_by                    varchar(10),
    desist_at                    timestamptz,
    contest_until                timestamptz,
    deposit_outcome              varchar(12) CHECK (deposit_outcome IN ('EN_ATTENTE', 'CONSERVE', 'CONTESTE', 'REMBOURSE')),
    cancel_reason                varchar(300),
    created_at                   timestamptz NOT NULL DEFAULT now(),
    updated_at                   timestamptz NOT NULL DEFAULT now(),
    created_by                   uuid,
    version                      bigint      NOT NULL DEFAULT 0
);
-- RG-30 : un seul client à la fois bloque un véhicule, garanti par la base.
CREATE UNIQUE INDEX uq_purchase_hold_vehicle ON purchase_holds (vehicle_id)
    WHERE status IN ('ACOMPTE_EN_ATTENTE', 'BLOQUEE');
CREATE INDEX ix_purchase_hold_parking ON purchase_holds (parking_id, created_at DESC);
CREATE INDEX ix_purchase_hold_client ON purchase_holds (client_id, created_at DESC);
CREATE INDEX ix_purchase_hold_due ON purchase_holds (expires_at) WHERE status = 'BLOQUEE';
CREATE INDEX ix_purchase_hold_contact ON purchase_holds (client_id, parking_id)
    WHERE status IN ('BLOQUEE', 'CONCLUE');

-- F-PRO-22 : l'annonce de location d'un véhicule bloqué pour achat est suspendue, puis rétablie.
ALTER TABLE listings ADD COLUMN suspended_for_purchase boolean NOT NULL DEFAULT false;
-- Durée du blocage propre à l'établissement, sinon celle de la plateforme (RG-30).
ALTER TABLE parkings ADD COLUMN purchase_hold_hours integer CHECK (purchase_hold_hours > 0);

INSERT INTO settings (key, value, type, description) VALUES
    ('sales.hold_hours', '72', 'INTEGER', 'Durée d''un blocage d''achat par défaut, en heures (RG-30)'),
    ('sales.hold_max_hours', '168', 'INTEGER', 'Durée maximale d''un blocage d''achat, en heures : 7 jours (RG-30)'),
    ('sales.hold_reminder_hours', '12', 'INTEGER', 'Rappel N heures avant la fin d''un blocage d''achat (13.2)'),
    ('sales.handover_release_hours', '72', 'INTEGER', 'Fonds d''une vente libérés N heures après la remise déclarée, sans contestation (8.7)'),
    ('sales.desist_contest_hours', '48', 'INTEGER', 'Le client peut contester un désistement déclaré par l''établissement pendant N heures (RG-31)'),
    ('sales.client_confirmation_hours', '72', 'INTEGER', 'Délai de réponse du client à « Avez-vous bien payé ? » pour une vente (8.4)'),
    ('sales.price_alert_percent', '20', 'INTEGER', 'Un prix final inférieur de plus de N % au prix affiché est signalé (8.5)');
