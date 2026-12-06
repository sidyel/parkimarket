package sn.parkimarket.common.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeMeter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.OptionalLong;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.SettingService;

/**
 * SEC-04 : nombre de requêtes de l'API par minute et par adresse IP (réglage
 * {@code security.requests.max_per_minute}). En mémoire : à revoir si l'API tourne sur plusieurs
 * instances. Désactivable seulement par {@code app.rate-limit.enabled=false} (tests).
 */
@Component
@ConditionalOnProperty(name = "app.rate-limit.enabled", havingValue = "true", matchIfMissing = true)
public class RequestRateLimiter {

    static final String MAX_PER_MINUTE = "security.requests.max_per_minute";
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final long MAX_TRACKED_ADDRESSES = 200_000;

    private record Counter(int capacity, Bucket bucket) {}

    private final SettingService settings;
    private final TimeMeter time;
    private final Cache<String, Counter> counters;

    public RequestRateLimiter(SettingService settings, Clock clock) {
        this.settings = settings;
        this.time = new TimeMeter() {
            @Override
            public long currentTimeNanos() {
                Instant now = clock.instant();
                return now.getEpochSecond() * 1_000_000_000L + now.getNano();
            }

            @Override
            public boolean isWallClockBased() {
                return true;
            }
        };
        this.counters = Caffeine.newBuilder()
                .maximumSize(MAX_TRACKED_ADDRESSES)
                .expireAfterAccess(WINDOW.multipliedBy(2))
                .ticker(time::currentTimeNanos)
                .build();
    }

    /** Compte une requête ; renvoie le délai d'attente en secondes si l'adresse a dépassé sa limite. */
    public OptionalLong tooMany(String address) {
        int capacity = settings.getInt(MAX_PER_MINUTE);
        // Un seuil modifié dans les réglages s'applique aussitôt : le compteur repart avec lui.
        Bucket bucket = counters.asMap()
                .compute(
                        address,
                        (ignored, current) -> current != null && current.capacity() == capacity
                                ? current
                                : new Counter(capacity, newBucket(capacity)))
                .bucket();
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            return OptionalLong.empty();
        }
        long seconds = Duration.ofNanos(probe.getNanosToWaitForRefill()).toSeconds();
        return OptionalLong.of(Math.max(1, seconds + 1));
    }

    private Bucket newBucket(int capacity) {
        return Bucket.builder()
                .addLimit(bandwidth -> bandwidth.capacity(capacity).refillIntervally(capacity, WINDOW))
                .withCustomTimePrecision(time)
                .build();
    }
}
