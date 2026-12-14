package sn.parkimarket.parking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.LocalTime;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Horaires d'un jour, 1 pour lundi (F-PRO-02) : fermé, ouvert 24 h/24, ou une ouverture avant la fermeture. */
@Embeddable
@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OpeningHours {

    @Column(nullable = false)
    private short dayOfWeek;

    private LocalTime opensAt;
    private LocalTime closesAt;

    @Column(nullable = false)
    private boolean closed;

    @Column(nullable = false)
    private boolean allDay;

    public OpeningHours(int dayOfWeek, LocalTime opensAt, LocalTime closesAt, boolean closed, boolean allDay) {
        if (dayOfWeek < 1 || dayOfWeek > 7) {
            throw new IllegalArgumentException("Jour inconnu");
        }
        if (closed && allDay) {
            throw new IllegalArgumentException("Un jour fermé n'est pas ouvert 24 h/24");
        }
        boolean timed = !closed && !allDay;
        if (timed && (opensAt == null || closesAt == null || !opensAt.isBefore(closesAt))) {
            throw new IllegalArgumentException("L'ouverture doit précéder la fermeture");
        }
        this.dayOfWeek = (short) dayOfWeek;
        this.opensAt = timed ? opensAt : null;
        this.closesAt = timed ? closesAt : null;
        this.closed = closed;
        this.allDay = allDay;
    }
}
