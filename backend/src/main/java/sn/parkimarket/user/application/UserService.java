package sn.parkimarket.user.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.user.domain.User;
import sn.parkimarket.user.infrastructure.UserRepository;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    public static final String PHONE_ALREADY_USED = "PHONE_ALREADY_USED";
    public static final String EMAIL_ALREADY_USED = "EMAIL_ALREADY_USED";

    private final UserRepository users;

    /**
     * Crée un compte à valider (F-CLI-01). Une inscription jamais validée sur le même numéro ou la
     * même adresse est remplacée : son identifiant devient inutilisable. Un compte validé, lui, bloque
     * le numéro et l'adresse (RG-03).
     */
    public User createPendingAccount(NewAccount account) {
        String email = User.normalizeEmail(account.email());
        List<User> existing = users.findByPhoneOrEmail(account.phone(), email);
        existing.stream().filter(User::isActivated).findFirst().ifPresent(holder -> {
            throw alreadyUsed(holder.getPhone().equals(account.phone()));
        });
        if (!existing.isEmpty()) {
            users.deleteAll(existing);
            // La suppression doit précéder l'insertion du même numéro.
            users.flush();
        }
        try {
            return users.saveAndFlush(User.register(
                    account.firstName(), account.lastName(), account.phone(), email, account.passwordHash()));
        } catch (DataIntegrityViolationException ex) {
            // Deux inscriptions simultanées : la contrainte de la base tranche.
            throw alreadyUsed(
                    String.valueOf(ex.getMostSpecificCause().getMessage()).contains("uq_users_phone"));
        }
    }

    /** Compte encore à valider, s'il existe. */
    @Transactional(readOnly = true)
    public Optional<User> findPending(UUID id) {
        return users.findById(id).filter(user -> !user.isActivated());
    }

    private static ApiException alreadyUsed(boolean phone) {
        return phone
                ? new ApiException(HttpStatus.CONFLICT, PHONE_ALREADY_USED, "Un compte existe déjà avec ce numéro.")
                : new ApiException(
                        HttpStatus.CONFLICT, EMAIL_ALREADY_USED, "Un compte existe déjà avec cette adresse e-mail.");
    }
}
