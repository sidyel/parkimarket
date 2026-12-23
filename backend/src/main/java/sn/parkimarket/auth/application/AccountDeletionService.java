package sn.parkimarket.auth.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.common.storage.FileType;
import sn.parkimarket.common.storage.Visibility;
import sn.parkimarket.user.application.AccountBlocker;
import sn.parkimarket.user.application.AccountEraser;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/**
 * F-CLI-06 : suppression du compte. Refusée tant qu'un achat, une location, une place, un abonnement de place ou un
 * litige est en cours, que de l'argent est dû dans un sens ou dans l'autre, qu'un établissement reste ouvert, ou qu'il
 * s'agit du dernier super-administrateur. Sinon les données personnelles sont effacées et l'historique financier
 * (transactions, commissions, reversements) est conservé, rattaché à un compte anonyme.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AccountDeletionService {

    public static final String NOT_DELETABLE = "ACCOUNT_NOT_DELETABLE";

    private final UserService users;
    private final SessionService sessions;
    private final LoginLimiter limiter;
    private final PasswordEncoder passwordEncoder;
    private final List<AccountBlocker> blockers;
    private final List<AccountEraser> erasers;
    private final FileStorage storage;
    private final AuditService audit;
    private final Clock clock;

    /** @return les motifs qui empêchent la suppression, sans rien supprimer */
    @Transactional(readOnly = true)
    public List<String> reasons(UUID userId) {
        return blockers.stream()
                .flatMap(blocker -> blocker.reasons(userId).stream())
                .distinct()
                .toList();
    }

    public void delete(UUID userId, String password, String address) {
        User user = users.findById(userId).filter(User::canSignIn).orElseThrow(SessionException::new);
        limiter.attempt(user.getPhone(), address);
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    PasswordChangeService.CURRENT_PASSWORD_INVALID,
                    "Le mot de passe est incorrect.");
        }
        limiter.succeeded(user.getPhone(), address);
        List<String> reasons = reasons(userId);
        if (!reasons.isEmpty()) {
            throw new ApiException(
                            HttpStatus.CONFLICT, NOT_DELETABLE, "Ce compte ne peut pas être supprimé pour le moment.")
                    .with("reasons", reasons);
        }
        String avatar = user.getAvatarPublicId();
        erasers.forEach(eraser -> eraser.erase(userId));
        // Aucun mot de passe ne correspond à ce haché : le compte ne peut plus s'ouvrir.
        users.anonymize(userId, passwordEncoder.encode(UUID.randomUUID().toString()), clock.instant());
        sessions.closeAll(userId);
        if (avatar != null) {
            storage.delete(avatar, FileType.JPEG, Visibility.PRIVATE);
            storage.delete(avatar, FileType.PNG, Visibility.PRIVATE);
        }
        audit.record("ACCOUNT_DELETED", "USER", userId, Map.of(), Map.of("deleted", true), address);
    }
}
