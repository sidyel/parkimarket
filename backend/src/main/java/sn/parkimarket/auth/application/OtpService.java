package sn.parkimarket.auth.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.auth.domain.OtpChannel;
import sn.parkimarket.auth.domain.OtpCheck;
import sn.parkimarket.auth.domain.OtpCode;
import sn.parkimarket.auth.domain.OtpPurpose;
import sn.parkimarket.auth.infrastructure.OtpCodeRepository;
import sn.parkimarket.common.error.ApiException;

/** Émission et vérification des codes à usage unique (SEC-04, SEC-05). */
@Service
@RequiredArgsConstructor
@Transactional
public class OtpService {

    public static final String OTP_RATE_LIMITED = "OTP_RATE_LIMITED";
    static final String LENGTH = "security.otp.length";
    static final String VALIDITY_MINUTES = "security.otp.validity_minutes";
    static final String MAX_ATTEMPTS = "security.otp.max_attempts";
    static final String MAX_SENDS_PER_ADDRESS = "security.otp.max_sends_per_hour";
    static final String MAX_SENDS_PER_TARGET = "security.otp.max_sends_per_target_hour";
    private static final Duration SEND_WINDOW = Duration.ofHours(1);

    private final OtpCodeRepository codes;
    private final SettingService settings;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    /**
     * Crée un code et laisse l'appelant décider de ce qui part. Le reste (durée, essais, limites) est
     * identique même quand rien n'est envoyé, pour que rien ne distingue un compte existant. Le code
     * précédent du même sujet est annulé ; le nouveau repart avec tous ses essais (SEC-05).
     *
     * @param target destinataire : numéro ou adresse visés
     * @param senderIp adresse IP à l'origine de la demande
     */
    public Instant issue(
            UUID subjectId,
            String target,
            String senderIp,
            OtpChannel channel,
            OtpPurpose purpose,
            CodeDelivery delivery) {
        Instant now = clock.instant();
        codes.lockTarget(target);
        if (!maySend(target, senderIp)) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    OTP_RATE_LIMITED,
                    "Trop de codes demandés. Réessayez dans une heure.");
        }
        revoke(subjectId, purpose);

        String code = randomDigits(settings.getInt(LENGTH));
        Duration validity = Duration.ofMinutes(settings.getInt(VALIDITY_MINUTES));
        Instant expiresAt = now.plus(validity);
        codes.save(new OtpCode(subjectId, target, senderIp, channel, purpose, passwordEncoder.encode(code), expiresAt));
        delivery.deliver(code, validity);
        return expiresAt;
    }

    /** Annule les codes en attente d'un sujet. */
    public void revoke(UUID subjectId, OtpPurpose purpose) {
        Instant now = clock.instant();
        codes.findBySubjectIdAndPurposeAndConsumedAtIsNull(subjectId, purpose)
                .forEach(previous -> previous.revoke(now));
    }

    /** SEC-04 : limite par destinataire et adresse IP, puis par destinataire. */
    private boolean maySend(String target, String senderIp) {
        return sendLimits().allow(recentSends(target, senderIp), recentSends(target));
    }

    /** Codes demandés pour ce destinataire dans l'heure écoulée. */
    public long recentSends(String target) {
        return codes.countByTargetAndCreatedAtAfter(target, clock.instant().minus(SEND_WINDOW));
    }

    /** Codes demandés pour ce destinataire depuis cette adresse IP dans l'heure écoulée. */
    public long recentSends(String target, String senderIp) {
        return codes.countByTargetAndSenderIpAndCreatedAtAfter(
                target, senderIp, clock.instant().minus(SEND_WINDOW));
    }

    public SendLimits sendLimits() {
        return new SendLimits(settings.getInt(MAX_SENDS_PER_ADDRESS), settings.getInt(MAX_SENDS_PER_TARGET));
    }

    /** @return le canal qui vient d'être prouvé */
    @Transactional(noRollbackFor = OtpException.class)
    public OtpChannel verify(UUID subjectId, OtpPurpose purpose, String code) {
        OtpCode current = codes.findFirstBySubjectIdAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
                        subjectId, purpose)
                .orElseThrow(OtpService::invalid);
        OtpCheck result = current.attempt(
                hash -> passwordEncoder.matches(code, hash), clock.instant(), settings.getInt(MAX_ATTEMPTS));
        return switch (result) {
            case ACCEPTED -> current.getChannel();
            case WRONG -> throw invalid();
            case EXPIRED ->
                throw new OtpException(OtpException.OTP_EXPIRED, "Ce code n'est plus valable. Demandez-en un nouveau.");
            case TOO_MANY_ATTEMPTS ->
                throw new OtpException(OtpException.OTP_TOO_MANY_ATTEMPTS, "Trop d'essais. Demandez un nouveau code.");
        };
    }

    static OtpException invalid() {
        return new OtpException(OtpException.OTP_INVALID, "Code incorrect. Vérifiez le message reçu.");
    }

    private String randomDigits(int length) {
        StringBuilder digits = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            digits.append(random.nextInt(10));
        }
        return digits.toString();
    }
}
