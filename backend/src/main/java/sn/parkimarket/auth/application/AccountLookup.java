package sn.parkimarket.auth.application;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sn.parkimarket.common.phone.PhoneNumber;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** Retrouve un compte par l'identifiant saisi : téléphone ou adresse e-mail prouvée (F-CLI-02). */
@Component
@RequiredArgsConstructor
class AccountLookup {

    private final UserService users;

    /**
     * @param identifier forme normalisée de la saisie
     * @param limitKey le téléphone du compte quand il existe, pour que les limites ne dépendent pas
     *     de l'identifiant choisi
     */
    record Result(String identifier, Optional<User> account) {

        String limitKey() {
            return account.map(User::getPhone).orElse(identifier);
        }
    }

    Result find(String input) {
        if (input.contains("@")) {
            String email = User.normalizeEmail(input);
            return new Result(email, users.findByVerifiedEmail(email));
        }
        String phone = PhoneNumber.parse(input).map(PhoneNumber::e164).orElse(input.strip());
        return new Result(phone, users.findByPhone(phone));
    }
}
