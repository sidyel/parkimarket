package sn.parkimarket.auth.application;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.TimeMeter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;

/**
 * SEC-04 : tentatives de connexion limitées par téléphone. En mémoire : à revoir si l'API tourne sur
 * plusieurs instances.
 */
@Component
public class LoginLimiter {

    public static final String LOGIN_RATE_LIMITED = "LOGIN_RATE_LIMITED";
    static final String MAX_ATTEMPTS = "security.login.max_attempts";
    static final String WINDOW_MINUTES = "security.login.window_minutes";
    private static final long MAX_TRACKED_KEYS = 100_000;
    /** Oubli d'un compteur resté inactif ; la fenêtre paramétrée ne doit pas le dépasser. */
    private static final Duration IDLE_EVICTION = Duration.ofDays(1);

    private final SettingService settings;
    private final TimeMeter time;
    private final Cache<String, Bucket> buckets;

    public LoginLimiter(SettingService settings, Clock clock) {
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
        this.buckets = Caffeine.newBuilder()
                .maximumSize(MAX_TRACKED_KEYS)
                .expireAfterAccess(IDLE_EVICTION)
                .ticker(time::currentTimeNanos)
                .build();
    }

    /** Compte une tentative ; refuse au-delà de la limite. */
    public void attempt(String key) {
        if (!buckets.get(key, ignored -> newBucket()).tryConsume(1)) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    LOGIN_RATE_LIMITED,
                    "Trop de tentatives. Réessayez dans quelques minutes.");
        }
    }

    /** Un mot de passe juste remet le compteur à zéro. */
    public void succeeded(String key) {
        buckets.invalidate(key);
    }

    private Bucket newBucket() {
        int attempts = settings.getInt(MAX_ATTEMPTS);
        Duration window = Duration.ofMinutes(settings.getInt(WINDOW_MINUTES));
        return Bucket.builder()
                .addLimit(limit -> limit.capacity(attempts).refillIntervally(attempts, window))
                .withCustomTimePrecision(time)
                .build();
    }
}
