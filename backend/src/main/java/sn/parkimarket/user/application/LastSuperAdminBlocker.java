package sn.parkimarket.user.application;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.user.domain.Role;
import sn.parkimarket.user.infrastructure.UserRepository;

/** F-CLI-06 : le dernier super-administrateur ne peut pas se supprimer (la plateforme resterait sans responsable). */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class LastSuperAdminBlocker implements AccountBlocker {

    private final UserRepository users;

    @Override
    public List<String> reasons(UUID userId) {
        boolean superAdmin = users.findById(userId)
                .map(user -> user.getRoles().contains(Role.SUPER_ADMIN))
                .orElse(false);
        return superAdmin && users.countByRole(Role.SUPER_ADMIN) <= 1 ? List.of("LAST_SUPER_ADMIN") : List.of();
    }
}
