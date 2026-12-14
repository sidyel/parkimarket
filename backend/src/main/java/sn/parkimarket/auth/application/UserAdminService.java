package sn.parkimarket.auth.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditEntry;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.Role;
import sn.parkimarket.user.domain.User;
import sn.parkimarket.user.domain.UserStatus;

/** F-ADM-10 : les comptes vus et gérés par l'administrateur, chaque action journalisée. */
@Service
@RequiredArgsConstructor
@Transactional
public class UserAdminService {

    public static final String SELF_ACTION = "SELF_ACTION";
    public static final String STATUS_CONFLICT = "USER_STATUS_CONFLICT";

    private static final String ENTITY = "USER";
    private static final int PAGE_SIZE = 20;

    private final UserService users;
    private final SessionService sessions;
    private final PasswordResetService resets;
    private final SecurityAlerts alerts;
    private final AuditService audit;

    public record Detail(User user, List<Entry> history) {}

    /** @param actorName administrateur qui a agi, {@code null} s'il n'existe plus */
    public record Entry(AuditEntry audit, String actorName) {}

    @Transactional(readOnly = true)
    public Page<User> search(String text, UserStatus status, int page) {
        return users.search(text, status, Math.max(page, 0), PAGE_SIZE);
    }

    @Transactional(readOnly = true)
    public Detail detail(UUID id) {
        User user = find(id);
        List<Entry> history = audit.history(ENTITY, id).stream()
                .map(entry -> new Entry(entry, name(entry.actorId())))
                .toList();
        return new Detail(user, history);
    }

    /** L'accès tombe aussitôt : statut lu à chaque requête, et jetons de renouvellement fermés. */
    public void suspend(UUID actorId, UUID id, String reason, String ip) {
        User user = target(actorId, id);
        if (user.getStatus() != UserStatus.ACTIF || user.isDeleted()) {
            throw statusConflict();
        }
        user.suspend();
        sessions.closeAll(id);
        audit.record(
                "USER_SUSPENDED",
                ENTITY,
                id,
                Map.of("status", UserStatus.ACTIF.name()),
                Map.of("status", UserStatus.SUSPENDU.name(), "reason", reason.strip()),
                ip);
        alerts.accountSuspended(user);
    }

    public void reactivate(UUID actorId, UUID id, String ip) {
        User user = target(actorId, id);
        if (user.getStatus() != UserStatus.SUSPENDU || user.isDeleted()) {
            throw statusConflict();
        }
        user.reactivate();
        audit.record(
                "USER_REACTIVATED",
                ENTITY,
                id,
                Map.of("status", UserStatus.SUSPENDU.name()),
                Map.of("status", UserStatus.ACTIF.name()),
                ip);
        alerts.accountReactivated(user);
    }

    /** Envoie un code au titulaire ; l'administrateur ne voit ni ne choisit jamais de mot de passe. */
    public void sendPasswordReset(UUID actorId, UUID id, String ip) {
        User user = target(actorId, id);
        if (!user.canSignIn()) {
            throw statusConflict();
        }
        resets.request(user.getPhone(), ip);
        audit.record("USER_PASSWORD_RESET_SENT", ENTITY, id, null, null, ip);
    }

    /** Personne n'agit sur son compte ; seul un super-administrateur agit sur un administrateur. */
    private User target(UUID actorId, UUID id) {
        if (id.equals(actorId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, SELF_ACTION, "Cette action ne s'applique pas à votre propre compte.");
        }
        User user = find(id);
        if (user.isAdministrator() && !find(actorId).getRoles().contains(Role.SUPER_ADMIN)) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, "Réservé au super-administrateur.");
        }
        return user;
    }

    private User find(UUID id) {
        return users.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Compte introuvable."));
    }

    private String name(UUID actorId) {
        if (actorId == null) {
            return null;
        }
        return users.findById(actorId)
                .map(actor -> actor.getFirstName() + " " + actor.getLastName())
                .orElse(null);
    }

    private static ApiException statusConflict() {
        return new ApiException(
                HttpStatus.CONFLICT, STATUS_CONFLICT, "Le statut du compte ne permet pas cette action.");
    }
}
