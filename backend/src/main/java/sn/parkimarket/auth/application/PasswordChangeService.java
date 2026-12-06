package sn.parkimarket.auth.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** Changement du mot de passe par son titulaire (SEC-01, SEC-02). */
@Service
@RequiredArgsConstructor
@Transactional
public class PasswordChangeService {

    public static final String CURRENT_PASSWORD_INVALID = "CURRENT_PASSWORD_INVALID";
    public static final String PASSWORD_UNCHANGED = "PASSWORD_UNCHANGED";

    private final UserService users;
    private final SessionService sessions;
    private final PasswordRules passwords;
    private final LoginLimiter limiter;
    private final SecurityAlerts alerts;
    private final PasswordEncoder passwordEncoder;

    /** @return une nouvelle connexion : toutes les précédentes sont révoquées */
    public Session change(UUID userId, String currentPassword, String newPassword, String address) {
        User user = users.findById(userId).filter(User::canSignIn).orElseThrow(SessionException::new);
        limiter.attempt(user.getPhone(), address);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw badRequest(CURRENT_PASSWORD_INVALID, "Le mot de passe actuel est incorrect.");
        }
        limiter.succeeded(user.getPhone(), address);
        passwords.check(newPassword);
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw badRequest(PASSWORD_UNCHANGED, "Choisissez un mot de passe différent de l'actuel.");
        }
        user.changePassword(passwordEncoder.encode(newPassword));
        sessions.closeAll(userId);
        alerts.passwordChanged(user);
        return sessions.open(user);
    }

    private static ApiException badRequest(String code, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, detail);
    }
}
