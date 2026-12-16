package sn.parkimarket.parking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** F-PRO-04 : une personne rattachée à un établissement, ou invitée à l'être par son numéro. */
@Entity
@Table(name = "parking_managers")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ParkingManager extends BaseEntity {

    public enum State {
        INVITE,
        ACTIF,
        DESACTIVE
    }

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false, updatable = false)
    private String phone;

    private UUID userId;

    @Column(nullable = false)
    private boolean active;

    @Column(nullable = false)
    private Instant invitationExpiresAt;

    public ParkingManager(UUID parkingId, String phone, Instant invitationExpiresAt) {
        this.parkingId = parkingId;
        this.phone = phone;
        invite(invitationExpiresAt);
    }

    /** Première invitation, ou nouvelle après un retrait ou une expiration. */
    public final void invite(Instant expiresAt) {
        this.active = true;
        this.userId = null;
        this.invitationExpiresAt = expiresAt;
    }

    public void attach(UUID userId, Instant now) {
        if (state(now) != State.INVITE) {
            throw new IllegalStateException("Aucune invitation en cours");
        }
        this.userId = userId;
    }

    public void deactivate() {
        this.active = false;
    }

    /** Une invitation expirée vaut un accès retiré. */
    public State state(Instant now) {
        if (!active) {
            return State.DESACTIVE;
        }
        if (userId != null) {
            return State.ACTIF;
        }
        return now.isBefore(invitationExpiresAt) ? State.INVITE : State.DESACTIVE;
    }
}
