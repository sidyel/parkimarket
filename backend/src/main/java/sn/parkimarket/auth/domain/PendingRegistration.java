package sn.parkimarket.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Inscription qui attend son code (F-CLI-01). Aucun compte n'existe tant qu'il n'est pas saisi. */
@Entity
@Table(name = "pending_registrations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PendingRegistration extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private String firstName;

    @Column(nullable = false, updatable = false)
    private String lastName;

    @Column(nullable = false, updatable = false)
    private String phone;

    @Column(updatable = false)
    private String email;

    @Column(nullable = false, updatable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OtpChannel channel;

    /** Révision des CGU publiée quand l'inscription a été demandée ; vide si elles ne l'étaient pas. */
    @Column
    private Integer termsRevision;

    public PendingRegistration(
            String firstName, String lastName, String phone, String email, String passwordHash, OtpChannel channel) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.phone = phone;
        this.email = email;
        this.passwordHash = passwordHash;
        this.channel = channel;
    }

    public void acceptTerms(Integer revision) {
        this.termsRevision = revision;
    }

    /** Coordonnée à laquelle part le code, et que sa saisie prouvera. */
    public String target() {
        return channel == OtpChannel.SMS ? phone : email;
    }

    /** La liste des pays couverts par SMS peut changer entre deux envois. */
    public void useChannel(OtpChannel newChannel) {
        this.channel = newChannel;
    }
}
