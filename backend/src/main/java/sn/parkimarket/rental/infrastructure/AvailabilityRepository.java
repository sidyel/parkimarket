package sn.parkimarket.rental.infrastructure;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Ce qui bloque le calendrier d'un véhicule : réservations actives (marge comprise) et maintenance. */
@Repository
@RequiredArgsConstructor
public class AvailabilityRepository {

    public record Slot(Instant startsAt, Instant endsAt) {}

    private final JdbcClient jdbc;

    public List<Slot> blocked(UUID vehicleId, Instant from, Instant to, Collection<String> statuses) {
        return jdbc.sql("""
                        SELECT lower(period) AS starts_at, upper(period) AS ends_at FROM reservations
                        WHERE vehicle_id = :vehicle AND status IN (:statuses)
                          AND period && tstzrange(:from, :to)
                        UNION ALL
                        SELECT lower(period), upper(period) FROM maintenance_periods
                        WHERE vehicle_id = :vehicle AND period && tstzrange(:from, :to)
                        ORDER BY 1
                        """)
                .param("vehicle", vehicleId)
                .param("statuses", statuses)
                .param("from", OffsetDateTime.ofInstant(from, ZoneOffset.UTC))
                .param("to", OffsetDateTime.ofInstant(to, ZoneOffset.UTC))
                .query(Slot.class)
                .list();
    }
}
