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
    static final String MAX_SENDS_PER_HOUR = "security.otp.max_sends_per_hour";
    private static final Duration SEND_WINDOW = Duration.ofHours(1);

    private final OtpCodeRepository codes;
    private final SettingService settings;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    /**
     * Crée un code et laisse l'appelant décider de ce qui part. Le reste (durée, essais, limite) est
     * identique même quand rien n'est envoyé, pour que rien ne distingue un compte existant.
     *
     * @param target clé de la limite d'envois : numéro ou adresse visés
     */
    public Instant issue(UUID subjectId, String target, OtpChannel channel, OtpPurpose purpose, CodeDelivery delivery) {
        Instant now = clock.instant();
        codes.lockTarget(target);
        if (recentSends(target) >= maxSendsPerHour()) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    OTP_RATE_LIMITED,
                    "Trop de codes demandés. Réessayez dans une heure.");
        }
        codes.findBySubjectIdAndPurposeAndConsumedAtIsNull(subjectId, purpose)
                .forEach(previous -> previous.revoke(now));

        String code = randomDigits(settings.getInt(LENGTH));
        Duration validity = Duration.ofMinutes(settings.getInt(VALIDITY_MINUTES));
        Instant expiresAt = now.plus(validity);
        codes.save(new OtpCode(subjectId, target, channel, purpose, passwordEncoder.encode(code), expiresAt));
        delivery.deliver(code, validity);
        return expiresAt;
    }

    /** Codes créés pour cette clé dans l'heure écoulée (SEC-04). */
    public long recentSends(String target) {
        return codes.countByTargetAndCreatedAtAfter(target, clock.instant().minus(SEND_WINDOW));
    }

    public int maxSendsPerHour() {
        return settings.getInt(MAX_SENDS_PER_HOUR);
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
