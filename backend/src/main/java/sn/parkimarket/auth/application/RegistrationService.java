package sn.parkimarket.auth.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.auth.domain.OtpChannel;
import sn.parkimarket.auth.domain.OtpPurpose;
import sn.parkimarket.auth.domain.PendingRegistration;
import sn.parkimarket.auth.infrastructure.PendingRegistrationRepository;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.phone.PhoneNumber;
import sn.parkimarket.content.application.ContentPageService;
import sn.parkimarket.notification.application.OtpNotifier;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/**
 * Inscription et validation par code (F-CLI-01). Le code part par SMS vers les pays autorisés, sinon
 * par e-mail, alors obligatoire. Il n'emprunte qu'un seul canal, pour que sa saisie prouve bien la
 * coordonnée.
 *
 * <p>La demande ne révèle jamais si un compte existe : la réponse est la même, seul le message reçu
 * change.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RegistrationService {

    public static final String INVALID_PHONE = "INVALID_PHONE";
    public static final String EMAIL_REQUIRED = "EMAIL_REQUIRED";
    public static final String REGISTRATION_NOT_FOUND = "REGISTRATION_NOT_FOUND";
    static final String SMS_COUNTRIES = "sms.allowed_countries";
    static final String RETENTION_HOURS = "security.registration.retention_hours";

    private final PendingRegistrationRepository registrations;
    private final UserService users;
    private final OtpService otp;
    private final OtpNotifier notifier;
    private final PasswordRules passwords;
    private final SettingService settings;
    private final PasswordEncoder passwordEncoder;
    private final ContentPageService content;
    private final Clock clock;

    @Transactional(readOnly = true)
    public RegistrationOptions options() {
        return new RegistrationOptions(
                smsCountries(),
                passwords.minLength(),
                settings.getInt(OtpService.LENGTH),
                content.currentTermsRevision().isPresent());
    }

    /** @param address adresse IP de l'appelant (SEC-04) */
    public RegistrationReceipt register(RegistrationCommand command, String address) {
        PhoneNumber phone = PhoneNumber.parse(command.phone())
                .orElseThrow(() -> badRequest(INVALID_PHONE, "Ce numéro de téléphone n'est pas valide."));
        String email = User.normalizeEmail(command.email());
        OtpChannel channel = channelFor(phone.region());
        requireEmail(channel, email);
        passwords.check(command.password());

        registrations.deleteByCreatedAtBefore(
                clock.instant().minus(Duration.ofHours(settings.getInt(RETENTION_HOURS))));
        PendingRegistration pending = registrations.save(new PendingRegistration(
                command.firstName().strip(),
                command.lastName().strip(),
                phone.e164(),
                email,
                passwordEncoder.encode(command.password()),
                channel));
        pending.acceptTerms(content.currentTermsRevision().orElse(null));
        return send(pending, address);
    }

    public RegistrationReceipt resend(UUID registrationId, String address) {
        PendingRegistration pending = find(registrationId);
        String region = PhoneNumber.parse(pending.getPhone())
                .map(PhoneNumber::region)
                .orElseThrow(() -> new IllegalStateException("Numéro enregistré invalide"));
        OtpChannel channel = channelFor(region);
        requireEmail(channel, pending.getEmail());
        pending.useChannel(channel);
        return send(pending, address);
    }

    @Transactional(noRollbackFor = OtpException.class)
    public void verify(UUID registrationId, String code) {
        PendingRegistration pending = find(registrationId);
        OtpChannel proven = otp.verify(pending.getId(), OtpPurpose.INSCRIPTION, code);
        if (accountExists(pending)) {
            // Aucun code n'a été envoyé pour ce cas : le refus est celui d'un code faux.
            throw OtpService.invalid();
        }
        User created = users.create(new NewAccount(
                pending.getFirstName(),
                pending.getLastName(),
                pending.getPhone(),
                pending.getEmail(),
                pending.getPasswordHash(),
                proven == OtpChannel.SMS,
                proven == OtpChannel.EMAIL));
        if (pending.getTermsRevision() != null) {
            users.recordTermsAcceptance(created.getId(), pending.getTermsRevision(), clock.instant());
        }
        registrations.deleteByPhone(pending.getPhone());
    }

    private RegistrationReceipt send(PendingRegistration pending, String address) {
        String target = pending.target();
        boolean exists = accountExists(pending);
        OtpChannel channel = pending.getChannel();
        Instant expiresAt = otp.issue(
                pending.getId(),
                target,
                address,
                channel,
                OtpPurpose.INSCRIPTION,
                (code, validity) -> deliver(channel, target, exists, code, validity));
        String masked = pending.getChannel() == OtpChannel.SMS ? Masking.phone(target) : Masking.email(target);
        return new RegistrationReceipt(pending.getId(), channel, masked, expiresAt);
    }

    /** Le titulaire d'un compte existant reçoit un message à la place du code (F-CLI-01). */
    private void deliver(OtpChannel channel, String target, boolean accountExists, String code, Duration validity) {
        switch (channel) {
            case SMS -> {
                if (accountExists) {
                    notifier.sendAccountNoticeBySms(target);
                } else {
                    notifier.sendBySms(target, code, validity);
                }
            }
            case EMAIL -> {
                if (accountExists) {
                    notifier.sendAccountNoticeByEmail(target);
                } else {
                    notifier.sendByEmail(target, code, validity);
                }
            }
        }
    }

    /** Un compte tient déjà le numéro, ou l'adresse que cette inscription prétend prouver. */
    private boolean accountExists(PendingRegistration pending) {
        return users.phoneTaken(pending.getPhone())
                || (pending.getChannel() == OtpChannel.EMAIL && users.verifiedEmailTaken(pending.getEmail()));
    }

    private PendingRegistration find(UUID registrationId) {
        return registrations
                .findById(registrationId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        REGISTRATION_NOT_FOUND,
                        "Cette inscription n'est plus en cours. Recommencez l'inscription."));
    }

    private OtpChannel channelFor(String region) {
        return smsCountries().contains(region) ? OtpChannel.SMS : OtpChannel.EMAIL;
    }

    private List<String> smsCountries() {
        return settings.getStringList(SMS_COUNTRIES);
    }

    private static void requireEmail(OtpChannel channel, String email) {
        if (channel == OtpChannel.EMAIL && email == null) {
            throw badRequest(
                    EMAIL_REQUIRED,
                    "Nous n'envoyons pas de SMS vers ce pays. Indiquez une adresse e-mail pour recevoir le code.");
        }
    }

    private static ApiException badRequest(String code, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, detail);
    }
}
