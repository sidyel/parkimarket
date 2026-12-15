package sn.parkimarket.common.time;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Fuseau de l'activité (RG-02) : les heures saisies et affichées sont celles de Dakar, tout est stocké en UTC.
 */
public final class BusinessTime {

    public static final ZoneId ZONE = ZoneId.of("Africa/Dakar");

    private BusinessTime() {}

    /** Heure saisie à Dakar → instant UTC. */
    public static Instant toInstant(LocalDateTime local) {
        return toInstant(local, ZONE);
    }

    static Instant toInstant(LocalDateTime local, ZoneId zone) {
        return local.atZone(zone).toInstant();
    }

    /** Instant UTC → heure affichée à Dakar. */
    public static LocalDateTime toLocal(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZONE);
    }
}
