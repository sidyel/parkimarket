package sn.parkimarket.alert.domain;

import java.time.Instant;
import java.util.UUID;

/** Une recherche enregistrée par un client (F-CLI-17). */
public record SearchAlert(
        UUID id,
        UUID userId,
        String name,
        AlertCriteria criteria,
        String stopToken,
        Instant createdAt,
        Instant checkedAt) {}
