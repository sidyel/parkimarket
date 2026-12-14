package sn.parkimarket.auth.application;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.phone.PhoneNumber;
import sn.parkimarket.user.domain.User;

/** Coordonnées prouvées par lesquelles on peut joindre un compte. */
@Component
@RequiredArgsConstructor
public class ContactChannels {

    private final SettingService settings;

    /** Un SMS seulement vers un numéro prouvé d'un pays couvert. */
    public Optional<String> smsNumber(User user) {
        boolean covered = PhoneNumber.parse(user.getPhone())
                .map(number -> settings.getStringList(RegistrationService.SMS_COUNTRIES)
                        .contains(number.region()))
                .orElse(false);
        return user.isPhoneVerified() && covered ? Optional.of(user.getPhone()) : Optional.empty();
    }

    public Optional<String> verifiedEmail(User user) {
        return user.isEmailVerified() ? Optional.ofNullable(user.getEmail()) : Optional.empty();
    }
}
