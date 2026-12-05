package sn.parkimarket.auth.application;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.auth.domain.PasswordPolicy;
import sn.parkimarket.common.error.ApiException;

/** SEC-01, avec la longueur minimale fixée par les paramètres. */
@Component
@RequiredArgsConstructor
public class PasswordRules {

    public static final String WEAK_PASSWORD = "WEAK_PASSWORD";
    static final String MIN_LENGTH = "security.password.min_length";

    private final SettingService settings;

    public int minLength() {
        return settings.getInt(MIN_LENGTH);
    }

    public void check(String password) {
        int minLength = minLength();
        if (!new PasswordPolicy(minLength).accepts(password)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    WEAK_PASSWORD,
                    "Choisissez un mot de passe d'au moins " + minLength
                            + " caractères avec une lettre et un chiffre.");
        }
    }
}
