package sn.parkimarket.auth.application;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.auth.domain.OtpChannel;
import sn.parkimarket.auth.domain.OtpPurpose;
import sn.parkimarket.auth.domain.PhoneNumber;
import sn.parkimarket.user.domain.User;

/**
 * Mot de passe oublié (F-CLI-03). Rien ne distingue un identifiant inconnu : un code est créé dans
 * tous les cas, avec la même limite et les mêmes essais ; il n'est envoyé que s'il y a un compte. La
 * limite de connexion ne s'applique pas ici, et une réinitialisation la lève (SEC-04).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class PasswordResetService {

    private final AccountLookup accounts;
    private final OtpService otp;
    private final PasswordRules passwords;
    private final SessionService sessions;
    private final LoginLimiter limiter;
    private final SettingService settings;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;

    /** @param address adresse IP de l'appelant (SEC-04) */
    public void request(String identifier, String address) {
        AccountLookup.Result found = accounts.find(identifier);
        Optional<User> account = found.account().filter(User::canSignIn);
        // Au-delà de la limite pour le compte, tous identifiants confondus, plus rien ne part, sans
        // le dire : le refus explicite ne porte que sur l'identifiant saisi.
        Optional<User> recipient = account.filter(user -> mayStillReceive(user, address));
        String phone = recipient.map(this::smsNumber).orElse(null);
        String email =
                recipient.filter(User::isEmailVerified).map(User::getEmail).orElse(null);
        OtpChannel channel = found.identifier().contains("@") ? OtpChannel.EMAIL : OtpChannel.SMS;

        otp.issue(
                subject(found.identifier()),
                found.identifier(),
                address,
                channel,
                OtpPurpose.MOT_DE_PASSE,
                (code, validity) -> {
                    if (phone != null || email != null) {
                        events.publishEvent(new PasswordResetCodeIssued(phone, email, code, validity));
                    }
                });
    }

    @Transactional(noRollbackFor = OtpException.class)
    public void reset(String identifier, String code, String newPassword) {
        // Vérifié avant le code, pour ne pas le consommer sur un mot de passe refusé.
        passwords.check(newPassword);
        AccountLookup.Result found = accounts.find(identifier);
        otp.verify(subject(found.identifier()), OtpPurpose.MOT_DE_PASSE, code);
        User user = found.account().filter(User::canSignIn).orElseThrow(OtpService::invalid);
        user.changePassword(passwordEncoder.encode(newPassword));
        sessions.closeAll(user.getId());
        // Un code demandé par l'autre identifiant ne doit plus servir.
        Stream.of(user.getPhone(), user.getEmail())
                .filter(Objects::nonNull)
                .forEach(other -> otp.revoke(subject(other), OtpPurpose.MOT_DE_PASSE));
        limiter.clear(user.getPhone());
    }

    private boolean mayStillReceive(User user, String address) {
        List<String> contacts = Stream.of(user.getPhone(), user.getEmail())
                .filter(Objects::nonNull)
                .toList();
        long fromAddress = contacts.stream()
                .mapToLong(contact -> otp.recentSends(contact, address))
                .sum();
        long total = contacts.stream().mapToLong(otp::recentSends).sum();
        return otp.sendLimits().allow(fromAddress, total);
    }

    /** Un SMS seulement vers un numéro prouvé d'un pays couvert. */
    private String smsNumber(User user) {
        boolean covered = PhoneNumber.parse(user.getPhone())
                .map(number -> settings.getStringList(RegistrationService.SMS_COUNTRIES)
                        .contains(number.region()))
                .orElse(false);
        return user.isPhoneVerified() && covered ? user.getPhone() : null;
    }

    /** Le code se rattache à l'identifiant saisi, qu'un compte existe ou non. */
    private static UUID subject(String identifier) {
        return UUID.nameUUIDFromBytes(("password-reset:" + identifier).getBytes(StandardCharsets.UTF_8));
    }
}
