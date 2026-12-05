package sn.parkimarket.auth.application;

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
import sn.parkimarket.auth.domain.PasswordPolicy;
import sn.parkimarket.auth.domain.PhoneNumber;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/**
 * Inscription et validation par code (F-CLI-01). Le code part par SMS vers les pays autorisés, sinon
 * par e-mail, alors obligatoire. Il n'emprunte qu'un seul canal, pour que sa saisie prouve bien la
 * coordonnée.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RegistrationService {

    public static final String INVALID_PHONE = "INVALID_PHONE";
    public static final String EMAIL_REQUIRED = "EMAIL_REQUIRED";
    public static final String WEAK_PASSWORD = "WEAK_PASSWORD";
    public static final String REGISTRATION_NOT_FOUND = "REGISTRATION_NOT_FOUND";
    static final String PASSWORD_MIN_LENGTH = "security.password.min_length";
    static final String SMS_COUNTRIES = "sms.allowed_countries";

    private final UserService users;
    private final OtpService otp;
    private final SettingService settings;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public RegistrationOptions options() {
        return new RegistrationOptions(
                smsCountries(), settings.getInt(PASSWORD_MIN_LENGTH), settings.getInt(OtpService.LENGTH));
    }

    public PendingRegistration register(RegistrationCommand command) {
        PhoneNumber phone = PhoneNumber.parse(command.phone())
                .orElseThrow(() -> badRequest(INVALID_PHONE, "Ce numéro de téléphone n'est pas valide."));
        String email = User.normalizeEmail(command.email());
        OtpChannel channel = channelFor(phone.region());
        if (channel == OtpChannel.EMAIL && email == null) {
            throw badRequest(
                    EMAIL_REQUIRED,
                    "Nous n'envoyons pas de SMS vers ce pays. Indiquez une adresse e-mail pour recevoir le code.");
        }
        int minLength = settings.getInt(PASSWORD_MIN_LENGTH);
        if (!new PasswordPolicy(minLength).accepts(command.password())) {
            throw badRequest(
                    WEAK_PASSWORD,
                    "Choisissez un mot de passe d'au moins " + minLength
                            + " caractères avec une lettre et un chiffre.");
        }
        User user = users.createPendingAccount(new NewAccount(
                command.firstName(),
                command.lastName(),
                phone.e164(),
                email,
                passwordEncoder.encode(command.password())));
        return send(user, channel);
    }

    public PendingRegistration resend(UUID registrationId) {
        User user = pending(registrationId);
        String region = PhoneNumber.parse(user.getPhone())
                .map(PhoneNumber::region)
                .orElseThrow(() -> new IllegalStateException("Numéro enregistré invalide"));
        OtpChannel channel = channelFor(region);
        if (channel == OtpChannel.EMAIL && user.getEmail() == null) {
            // La liste des pays a changé depuis l'inscription : recommencer avec une adresse e-mail.
            throw badRequest(EMAIL_REQUIRED, "Recommencez l'inscription en indiquant une adresse e-mail.");
        }
        return send(user, channel);
    }

    @Transactional(noRollbackFor = OtpException.class)
    public void verify(UUID registrationId, String code) {
        User user = pending(registrationId);
        switch (otp.verify(user.getId(), OtpPurpose.INSCRIPTION, code)) {
            case SMS -> user.confirmPhone();
            case EMAIL -> user.confirmEmail();
        }
    }

    private PendingRegistration send(User user, OtpChannel channel) {
        String target = channel == OtpChannel.SMS ? user.getPhone() : user.getEmail();
        IssuedOtp issued = otp.issue(user.getId(), target, channel, OtpPurpose.INSCRIPTION);
        String masked = channel == OtpChannel.SMS ? Masking.phone(target) : Masking.email(target);
        return new PendingRegistration(user.getId(), channel, masked, issued.expiresAt());
    }

    private User pending(UUID registrationId) {
        return users.findPending(registrationId)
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

    private static ApiException badRequest(String code, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, detail);
    }
}
