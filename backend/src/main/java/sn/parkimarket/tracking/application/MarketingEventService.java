package sn.parkimarket.tracking.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;

/**
 * MKT-10, MKT-11 : événements {@code AddToWishlist} et {@code Lead} côté serveur, avec le même {@code event_id} que le
 * Pixel du navigateur ({@code wishlist-<annonce>}, {@code lead-<essai, offre ou achat>}) pour que Meta élimine le
 * doublon. Enregistrés seulement si le visiteur a accepté la publicité ; seul l'identifiant haché (SHA-256) part.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class MarketingEventService {

    public enum Kind {
        WISHLIST("AddToWishlist", Pattern.compile("wishlist-[0-9a-f-]{36}")),
        LEAD("Lead", Pattern.compile("lead-[0-9a-f-]{36}"));

        final String metaName;
        final Pattern id;

        Kind(String metaName, Pattern id) {
            this.metaName = metaName;
            this.id = id;
        }
    }

    private static final int BATCH = 50;

    private final JdbcClient jdbc;
    private final TrackingConfigService config;
    private final MetaConversionsGateway gateway;
    private final SettingService settings;
    private final Clock clock;

    /** @return vrai si l'événement a été gardé pour l'envoi */
    public boolean record(UUID userId, Kind kind, String eventId, boolean adsConsent) {
        if (eventId == null || !kind.id.matcher(eventId).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EVENT_ID", "Identifiant d'événement invalide.");
        }
        if (!adsConsent) {
            return false;
        }
        return jdbc.sql("""
                        INSERT INTO marketing_events (event_id, name, user_id, created_at)
                        VALUES (:id, :name, :user, :now)
                        ON CONFLICT (event_id) DO NOTHING
                        """)
                        .param("id", eventId)
                        .param("name", kind.metaName)
                        .param("user", userId)
                        .param("now", java.sql.Timestamp.from(clock.instant()))
                        .update()
                > 0;
    }

    private record Pending(String eventId, String name, UUID userId) {}

    /** @return le nombre d'événements envoyés */
    public int sendPending() {
        var meta = config.meta();
        if (meta.isEmpty()) {
            return 0;
        }
        String site = settings.getText("seo.site_url").orElse("");
        List<Pending> pending =
                jdbc.sql("""
                        SELECT event_id, name, user_id FROM marketing_events
                        WHERE sent_at IS NULL ORDER BY created_at LIMIT :limit
                        """).param("limit", BATCH).query(Pending.class).list();
        int sent = 0;
        for (Pending event : pending) {
            try {
                gateway.send(new MetaConversionsGateway.Event(
                        meta.get().pixelId(),
                        event.name(),
                        event.eventId(),
                        clock.instant(),
                        site + "/",
                        sha256(event.userId().toString())));
                jdbc.sql("UPDATE marketing_events SET sent_at = :now WHERE event_id = :id")
                        .param("now", java.sql.Timestamp.from(clock.instant()))
                        .param("id", event.eventId())
                        .update();
                sent++;
            } catch (RuntimeException failure) {
                log.warn(
                        "Événement {} non envoyé : {}",
                        event.eventId(),
                        failure.getClass().getSimpleName());
            }
        }
        return sent;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
