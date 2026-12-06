package sn.parkimarket.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Predicate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Code à usage unique, conservé haché (SEC-05). */
@Entity
@Table(name = "otp_codes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OtpCode extends BaseEntity {

    /** Inscription en attente ou compte auquel le code est destiné. */
    @Column(nullable = true)
    private UUID subjectId;

    @Column(nullable = false, updatable = false)
    private String target;

    /** Adresse IP à l'origine de la demande, pour la limite d'envois (SEC-04). */
    @Column(updatable = false)
    private String senderIp;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private OtpChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private OtpPurpose purpose;

    @Column(nullable = false, updatable = false)
    private String codeHash;

    @Column(nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private int attempts;

    private Instant consumedAt;

    public OtpCode(
            UUID subjectId,
            String target,
            String senderIp,
            OtpChannel channel,
            OtpPurpose purpose,
            String codeHash,
            Instant expiresAt) {
        this.subjectId = subjectId;
        this.target = target;
        this.senderIp = senderIp;
        this.channel = channel;
        this.purpose = purpose;
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
    }

    /** Compte l'essai ; un code accepté ne peut plus servir. */
    public OtpCheck attempt(Predicate<String> matchesHash, Instant now, int maxAttempts) {
        if (consumedAt != null || !now.isBefore(expiresAt)) {
            return OtpCheck.EXPIRED;
        }
        if (attempts >= maxAttempts) {
            return OtpCheck.TOO_MANY_ATTEMPTS;
        }
        attempts++;
        if (!matchesHash.test(codeHash)) {
            return attempts >= maxAttempts ? OtpCheck.TOO_MANY_ATTEMPTS : OtpCheck.WRONG;
        }
        consumedAt = now;
        return OtpCheck.ACCEPTED;
    }

    /** Un nouveau code remplace les précédents. */
    public void revoke(Instant now) {
        if (consumedAt == null) {
            consumedAt = now;
        }
    }
}
