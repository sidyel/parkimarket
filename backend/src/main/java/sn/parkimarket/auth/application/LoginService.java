package sn.parkimarket.auth.application;

import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.auth.domain.PhoneNumber;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** Connexion par téléphone ou adresse e-mail prouvée (F-CLI-02). */
@Service
@Transactional
public class LoginService {

    public static final String INVALID_CREDENTIALS = "INVALID_CREDENTIALS";
    public static final String ACCOUNT_SUSPENDED = "ACCOUNT_SUSPENDED";

    private final UserService users;
    private final SessionService sessions;
    private final LoginLimiter limiter;
    private final PasswordEncoder passwordEncoder;
    /** Vérifié quand le compte n'existe pas, pour que la réponse prenne le même temps. */
    private final String absentHash;

    public LoginService(
            UserService users, SessionService sessions, LoginLimiter limiter, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.sessions = sessions;
        this.limiter = limiter;
        this.passwordEncoder = passwordEncoder;
        this.absentHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public Session login(String identifier, String password) {
        boolean byEmail = identifier.contains("@");
        String normalized = byEmail
                ? User.normalizeEmail(identifier)
                : PhoneNumber.parse(identifier).map(PhoneNumber::e164).orElse(identifier.strip());
        Optional<User> account = byEmail ? users.findByVerifiedEmail(normalized) : users.findByPhone(normalized);
        // La limite porte sur le téléphone, quel que soit l'identifiant saisi.
        String key = account.map(User::getPhone).orElse(normalized);
        limiter.attempt(key);

        boolean matches = passwordEncoder.matches(
                password, account.map(User::getPasswordHash).orElse(absentHash));
        User user = account.filter(found -> matches && !found.isDeleted()).orElseThrow(LoginService::invalid);
        limiter.succeeded(key);
        if (!user.canSignIn()) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, ACCOUNT_SUSPENDED, "Ce compte est suspendu. Contactez l'assistance.");
        }
        return sessions.open(user);
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS, "Identifiant ou mot de passe incorrect.");
    }
}
