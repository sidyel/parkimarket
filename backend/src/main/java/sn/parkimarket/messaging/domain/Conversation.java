package sn.parkimarket.messaging.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** F-CLI-52 : une seule conversation par client et par établissement. */
@Entity
@Table(name = "conversations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Conversation extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false, updatable = false)
    private UUID clientId;

    private Instant lastMessageAt;

    private Instant clientSmsSentAt;

    private Instant staffSmsSentAt;

    public Conversation(UUID parkingId, UUID clientId) {
        this.parkingId = parkingId;
        this.clientId = clientId;
    }

    public void messageSent(Instant at) {
        this.lastMessageAt = at;
    }

    /** 13.2 : le SMS de la série en cours est parti ; il n'y en aura pas d'autre avant une lecture. */
    public void smsSent(Side to, Instant at) {
        if (to == Side.CLIENT) {
            clientSmsSentAt = at;
        } else {
            staffSmsSentAt = at;
        }
    }

    /** Une lecture clôt la série : le prochain message non lu pourra de nouveau déclencher un SMS. */
    public void read(Side by) {
        smsSent(by, null);
    }
}
