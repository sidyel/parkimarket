-- Lot 1 : SEC-04 revue pour les codes. Envois limités par destinataire et adresse IP, puis par
-- destinataire toutes adresses confondues (coût des SMS).

ALTER TABLE otp_codes ADD COLUMN sender_ip varchar(64);

CREATE INDEX ix_otp_codes_target_sender ON otp_codes (target, sender_ip, created_at);

UPDATE settings SET description = 'Envois de code par heure, par destinataire et adresse IP'
    WHERE key = 'security.otp.max_sends_per_hour';

INSERT INTO settings (key, value, type, description) VALUES
    ('security.otp.max_sends_per_target_hour', '10', 'INTEGER', 'Envois de code par heure et par destinataire, toutes adresses IP confondues');
