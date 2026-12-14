package sn.parkimarket.auth.application;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.phone.PhoneNumber;
import sn.parkimarket.user.application.UserService;

/**
 * Crée le premier super-administrateur s'il n'en existe aucun. Son mot de passe, connu de qui a
 * préparé l'environnement, doit être changé à la première connexion.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(AdminProperties.class)
public class FirstAdminInitializer implements ApplicationRunner {

    private final AdminProperties admin;
    private final UserService users;
    private final PasswordRules passwords;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(ApplicationArguments args) {
        if (users.hasSuperAdmin()) {
            return;
        }
        if (!admin.provided()) {
            log.info("Aucun administrateur : renseignez ADMIN_PHONE et ADMIN_PASSWORD pour le créer.");
            return;
        }
        String phone = PhoneNumber.parse(admin.phone())
                .map(PhoneNumber::e164)
                .orElseThrow(() -> new IllegalStateException("ADMIN_PHONE n'est pas un numéro international valide."));
        try {
            passwords.check(admin.password());
        } catch (ApiException ex) {
            throw new IllegalStateException("ADMIN_PASSWORD est trop faible. " + ex.getMessage());
        }
        if (users.phoneTaken(phone)) {
            // Un compte existant n'est jamais promu d'office.
            log.warn("ADMIN_PHONE appartient déjà à un compte : aucun administrateur créé.");
            return;
        }
        users.createFirstAdministrator(phone, passwordEncoder.encode(admin.password()));
        log.info("Premier administrateur créé ; son mot de passe devra être changé à la première connexion.");
    }
}
