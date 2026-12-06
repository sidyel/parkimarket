package sn.parkimarket.auth.application;

import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.auth.domain.EmailChange;
import sn.parkimarket.auth.domain.OtpChannel;
import sn.parkimarket.auth.domain.OtpPurpose;
import sn.parkimarket.auth.infrastructure.EmailChangeRepository;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.notification.application.OtpNotifier;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/**
 * F-CLI-04 : une adresse e-mail n'est appliquée qu'après saisie du code qu'elle a reçu. Le mot de
 * passe est redemandé : l'adresse prouvée sert à se connecter et à réinitialiser le mot de passe.
 * Rien ne dit si l'adresse appartient déjà à un autre compte : seul le message reçu change.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class EmailChangeService {

    public static final String EMAIL_UNCHANGED = "EMAIL_UNCHANGED";

    private final UserService users;
    private final EmailChangeRepository changes;
    private final OtpService otp;
    private final OtpNotifier notifier;
    private final LoginLimiter limiter;
    private final SecurityAlerts alerts;
    private final PasswordEncoder passwordEncoder;

    /**
     * @param address adresse IP de l'appelant (SEC-04)
     * @return l'expiration du code envoyé à la nouvelle adresse
     */
    public Instant request(UUID userId, String newEmail, String currentPassword, String address) {
        User user = find(userId);
        limiter.attempt(user.getPhone(), address);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw badRequest(PasswordChangeService.CURRENT_PASSWORD_INVALID, "Le mot de passe actuel est incorrect.");
        }
        limiter.succeeded(user.getPhone(), address);
        String email = User.normalizeEmail(newEmail);
        if (user.isEmailVerified() && email.equals(user.getEmail())) {
            throw badRequest(EMAIL_UNCHANGED, "Cette adresse est déjà celle de votre compte.");
        }
        EmailChange change = changes.findByUserId(userId).orElseGet(() -> new EmailChange(userId, email));
        change.retarget(email);
        change = changes.saveAndFlush(change);
        boolean taken = users.verifiedEmailTaken(email);
        return otp.issue(
                change.getId(), email, address, OtpChannel.EMAIL, OtpPurpose.CHANGEMENT_EMAIL, (code, validity) -> {
                    if (taken) {
                        notifier.sendAccountNoticeByEmail(email);
                    } else {
                        notifier.sendByEmail(email, code, validity);
                    }
                });
    }

    @Transactional(noRollbackFor = OtpException.class)
    public User confirm(UUID userId, String code) {
        User user = find(userId);
        EmailChange change = changes.findByUserId(userId).orElseThrow(OtpService::invalid);
        otp.verify(change.getId(), OtpPurpose.CHANGEMENT_EMAIL, code);
        if (users.verifiedEmailTaken(change.getNewEmail())) {
            // Aucun code n'a été envoyé pour ce cas : le refus est celui d'un code faux.
            throw OtpService.invalid();
        }
        String previous = user.isEmailVerified() ? user.getEmail() : null;
        users.changeVerifiedEmail(user, change.getNewEmail());
        alerts.emailChanged(user, previous);
        changes.delete(change);
        return user;
    }

    private User find(UUID userId) {
        return users.findById(userId).filter(User::canSignIn).orElseThrow(SessionException::new);
    }

    private static ApiException badRequest(String code, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, detail);
    }
}
