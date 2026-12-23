package sn.parkimarket.user.application;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.user.domain.Role;
import sn.parkimarket.user.domain.User;
import sn.parkimarket.user.domain.UserStatus;
import sn.parkimarket.user.infrastructure.UserRepository;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserRepository users;
    private final org.springframework.context.ApplicationEventPublisher events;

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

    /** F-ADM-10 : par nom, e-mail ou numéro, les comptes les plus récents d'abord. */
    @Transactional(readOnly = true)
    public Page<User> search(String text, UserStatus status, int page, int size) {
        String query = text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
        // Un numéro se saisit souvent avec des espaces.
        String digits = query.replaceAll("[\\s.+-]", "");
        String phone = query.isEmpty() ? "%" : digits.matches("\\d+") ? "%" + digits + "%" : "";
        return users.search(
                "%" + query.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%",
                phone,
                status,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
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
        User saved = users.saveAndFlush(user);
        if (saved.isPhoneVerified()) {
            events.publishEvent(new PhoneProven(saved.getId(), saved.getPhone()));
        }
        return saved;
    }

    /** F-CLI-06 : anonymise le compte ; les contrôles et les autres modules sont faits par l'appelant. */
    public void anonymize(UUID id, String unusablePasswordHash, Instant when) {
        users.findById(id).orElseThrow().anonymize(unusablePasswordHash, when);
    }

    /** F-CLI-01 : version des CGU affichée à l'inscription. */
    public void recordTermsAcceptance(UUID id, int revision, Instant at) {
        users.findById(id).orElseThrow().acceptTerms(revision, at);
    }

    public void grantManager(UUID id) {
        users.findById(id).orElseThrow().becomeManager();
    }

    public void revokeManager(UUID id) {
        users.findById(id).orElseThrow().stopManaging();
    }

    @Transactional(readOnly = true)
    public boolean hasSuperAdmin() {
        return users.countByRole(Role.SUPER_ADMIN) > 0;
    }

    /** Destinataires des alertes « À traiter » : les administrateurs actifs dont l'adresse est prouvée. */
    @Transactional(readOnly = true)
    public java.util.List<String> administratorEmails() {
        return users.administratorEmails();
    }

    public void grantOwner(UUID id) {
        users.findById(id).orElseThrow().becomeOwner();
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
    /** Prénom et nom, pour afficher « qui » dans le journal d'audit (F-ADM-53). */
    public java.util.Map<UUID, String> displayNames(java.util.Collection<UUID> ids) {
        return users.findAllById(ids).stream()
                .collect(java.util.stream.Collectors.toMap(
                        User::getId, user -> user.getFirstName() + " " + user.getLastName()));
    }

    /** 8.4 : le client ne s'est pas présenté. */
    public void registerNoShow(UUID id) {
        users.findById(id).orElseThrow().registerNoShow();
    }

    public void cancelNoShow(UUID id) {
        users.findById(id).orElseThrow().cancelNoShow();
    }

    public int noShowCount(UUID id) {
        return users.findById(id).map(User::getNoShowCount).orElse(0);
    }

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

    /** F-ADM-01. */
    public long countNewClients(java.time.Instant from, java.time.Instant to) {
        return users.countNewClients(from, to);
    }
}
