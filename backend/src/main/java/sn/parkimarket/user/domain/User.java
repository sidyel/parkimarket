package sn.parkimarket.user.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Compte d'une personne (cahier des charges 10.1). */
@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseEntity {

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    /** Numéro au format E.164, unique (RG-03). */
    @Column(nullable = false, unique = true)
    private String phone;

    private String email;

    @Column(nullable = false)
    private String passwordHash;

    /** Identifiant de la photo dans le stockage, jamais une adresse. */
    private String avatarPublicId;

    private String address;
    private String city;
    private LocalDate birthDate;

    /** Date d'obtention du permis (RG-14). */
    private LocalDate licenseDate;

    @Column(nullable = false)
    private String locale = "fr";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status = UserStatus.ACTIF;

    @Column(nullable = false)
    private boolean phoneVerified;

    @Column(nullable = false)
    private boolean emailVerified;

    @Column(nullable = false)
    private boolean identityVerified;

    @Column(nullable = false)
    private int noShowCount;

    /** F-CLI-01 : révision des CGU affichée à l'inscription, et quand. */
    private Integer termsRevision;

    private java.time.Instant termsAcceptedAt;

    /** 8.4 : une absence à une réservation confirmée. */
    /** 8.4 : l'administrateur annule une absence contestée à raison. */
    public void cancelNoShow() {
        if (noShowCount > 0) {
            this.noShowCount--;
        }
    }

    /** F-CLI-06 : les données personnelles disparaissent, l'identifiant reste pour l'historique financier. */
    public void anonymize(String unusablePasswordHash, Instant when) {
        this.firstName = "Utilisateur";
        this.lastName = "supprimé";
        // 16 caractères au plus, jamais un numéro E.164 (pas de « + ») : le vrai numéro redevient libre.
        this.phone = "x" + getId().toString().replace("-", "").substring(0, 15);
        this.email = null;
        this.passwordHash = unusablePasswordHash;
        this.avatarPublicId = null;
        this.address = null;
        this.city = null;
        this.birthDate = null;
        this.licenseDate = null;
        this.locale = "fr";
        this.phoneVerified = false;
        this.emailVerified = false;
        this.identityVerified = false;
        this.status = UserStatus.SUPPRIME;
        this.deletedAt = when;
    }

    public void acceptTerms(int revision, java.time.Instant at) {
        this.termsRevision = revision;
        this.termsAcceptedAt = at;
    }

    public void registerNoShow() {
        this.noShowCount++;
    }

    @Column(nullable = false)
    private boolean mustChangePassword;

    private Instant deletedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    private Set<Role> roles = new HashSet<>();

    /** Compte créé une fois le code saisi (F-CLI-01). */
    public static User register(String firstName, String lastName, String phone, String email, String passwordHash) {
        User user = new User();
        user.firstName = firstName.strip();
        user.lastName = lastName.strip();
        user.phone = phone;
        user.email = normalizeEmail(email);
        user.passwordHash = passwordHash;
        user.roles.add(Role.CLIENT);
        return user;
    }

    public static String normalizeEmail(String email) {
        return email == null || email.isBlank() ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    public Set<Role> getRoles() {
        return roles.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(roles));
    }

    /** Un compte suspendu ou supprimé n'ouvre plus de connexion. */
    /** Attribué à la validation d'un premier établissement ; conservé ensuite. */
    public void becomeOwner() {
        roles.add(Role.OWNER);
    }

    /** F-PRO-04 : porté tant que la personne gère au moins un établissement. */
    public void becomeManager() {
        roles.add(Role.MANAGER);
    }

    public void stopManaging() {
        roles.remove(Role.MANAGER);
    }

    public boolean canSignIn() {
        return status == UserStatus.ACTIF && !isDeleted();
    }

    public boolean isDeleted() {
        return deletedAt != null || status == UserStatus.SUPPRIME;
    }

    /** F-ADM-10 : un compte actif seulement. */
    public void suspend() {
        transition(UserStatus.ACTIF, UserStatus.SUSPENDU);
    }

    /** F-ADM-10 : un compte suspendu seulement. */
    public void reactivate() {
        transition(UserStatus.SUSPENDU, UserStatus.ACTIF);
    }

    public boolean isAdministrator() {
        return roles.contains(Role.ADMIN) || roles.contains(Role.SUPER_ADMIN);
    }

    private void transition(UserStatus from, UserStatus to) {
        if (status != from || deletedAt != null) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + to);
        }
        this.status = to;
    }

    /** Premier super-administrateur : mot de passe provisoire, à changer à la première connexion. */
    public static User firstAdministrator(String phone, String passwordHash) {
        User user = register("Administrateur", "ParkiMarket", phone, null, passwordHash);
        user.roles.clear();
        user.roles.add(Role.SUPER_ADMIN);
        user.phoneVerified = true;
        user.mustChangePassword = true;
        return user;
    }

    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        this.mustChangePassword = false;
    }

    public void updateProfile(
            String firstName, String lastName, String address, String city, LocalDate birthDate, String locale) {
        this.firstName = firstName.strip();
        this.lastName = lastName.strip();
        this.address = blankToNull(address);
        this.city = blankToNull(city);
        this.birthDate = birthDate;
        this.locale = locale;
    }

    /** RG-14 : dates du conducteur, déjà contrôlées par le service. */
    public void changeDriver(LocalDate birthDate, LocalDate licenseDate) {
        this.birthDate = birthDate;
        this.licenseDate = licenseDate;
    }

    /** Recalculé à chaque décision sur une pièce, jamais saisi. */
    public void changeIdentityVerified(boolean verified) {
        this.identityVerified = verified;
    }

    /** @param publicId identifiant de la photo, ou {@code null} pour la retirer */
    public void changeAvatar(String publicId) {
        this.avatarPublicId = publicId;
    }

    /** Adresse prouvée par un code : elle remplace la précédente. */
    public void changeVerifiedEmail(String newEmail) {
        this.email = normalizeEmail(newEmail);
        confirmEmail();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public void confirmPhone() {
        this.phoneVerified = true;
    }

    public void confirmEmail() {
        if (email == null) {
            throw new IllegalStateException("Aucune adresse e-mail à confirmer");
        }
        this.emailVerified = true;
    }
}
