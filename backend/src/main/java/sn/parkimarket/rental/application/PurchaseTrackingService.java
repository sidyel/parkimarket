package sn.parkimarket.rental.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.tracking.application.MetaConversionsGateway;
import sn.parkimarket.tracking.application.TrackingConfigService;

/**
 * MKT-10, MKT-11 : événement `Purchase` côté serveur pour chaque réservation confirmée dont le client a accepté la
 * publicité. Le même `event_id` est utilisé par le Pixel dans le navigateur (`purchase-<identifiant>`) pour éviter les
 * doublons. Seul un identifiant haché (SHA-256) et le montant partent chez Meta.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PurchaseTrackingService {

    private static final int BATCH = 50;

    /** Identifiant partagé avec le navigateur. */
    public static String eventId(Reservation reservation) {
        return "purchase-" + reservation.getId();
    }

    private final ReservationRepository reservations;
    private final TrackingConfigService config;
    private final MetaConversionsGateway gateway;
    private final SettingService settings;
    private final Clock clock;

    /** @return le nombre d'événements envoyés */
    public int sendPending() {
        var meta = config.meta();
        if (meta.isEmpty()) {
            return 0;
        }
        String site = settings.getText("seo.site_url").orElse("");
        List<Reservation> pending = reservations.untrackedPurchases(PageRequest.of(0, BATCH));
        int sent = 0;
        for (Reservation reservation : pending) {
            try {
                gateway.send(new MetaConversionsGateway.Purchase(
                        meta.get().pixelId(),
                        eventId(reservation),
                        clock.instant(),
                        site + "/mes-reservations/" + reservation.getId(),
                        sha256(reservation.getClientId().toString()),
                        reservation.getTotalAmount()));
                reservation.purchaseTracked(clock.instant());
                sent++;
            } catch (RuntimeException failure) {
                // Retenté au prochain passage ; rien de personnel dans le journal.
                log.warn(
                        "Événement {} non envoyé : {}",
                        eventId(reservation),
                        failure.getClass().getSimpleName());
            }
        }
        return sent;
    }

    static String sha256(String value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
