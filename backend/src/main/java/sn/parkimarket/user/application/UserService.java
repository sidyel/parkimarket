package sn.parkimarket.user.application;

import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.user.domain.Role;
import sn.parkimarket.user.domain.User;
import sn.parkimarket.user.infrastructure.UserRepository;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserRepository users;

    /** RG-03 : un numéro n'appartient qu'à un compte. */
    @Transactional(readOnly = true)
    public boolean phoneTaken(String phone) {
        return users.existsByPhone(phone);
    }

    /** Une adresse n'appartient à un compte qu'une fois prouvée par un code. */
    @Transactional(readOnly = true)
    public boolean verifiedEmailTaken(String email) {
        return email != null
                && users.findByVerifiedEmail(User.normalizeEmail(email)).isPresent();
    }

    public User create(NewAccount account) {
        User user = User.register(
                account.firstName(), account.lastName(), account.phone(), account.email(), account.passwordHash());
        if (account.phoneVerified()) {
            user.confirmPhone();
        }
        if (account.emailVerified()) {
            user.confirmEmail();
        }
        return users.saveAndFlush(user);
    }

    @Transactional(readOnly = true)
    public boolean hasSuperAdmin() {
        return users.countByRole(Role.SUPER_ADMIN) > 0;
    }

    /** @param email adresse que son titulaire vient de prouver */
    public void changeVerifiedEmail(User user, String email) {
        user.changeVerifiedEmail(email);
        users.saveAndFlush(user);
    }

    public User createFirstAdministrator(String phone, String passwordHash) {
        return users.save(User.firstAdministrator(phone, passwordHash));
    }

    @Transactional(readOnly = true)
    public Optional<User> findById(UUID id) {
        return users.findById(id);
    }

    /** @param email en minuscules */
    @Transactional(readOnly = true)
    public Optional<User> findByVerifiedEmail(String email) {
        return users.findByVerifiedEmail(email);
    }

    @Transactional(readOnly = true)
    public Optional<User> findByPhone(String phone) {
        return users.findByPhone(phone);
    }
}
