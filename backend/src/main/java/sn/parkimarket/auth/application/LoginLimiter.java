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
 * SEC-04 : échecs de connexion limités par couple téléphone et adresse IP, puis, à un seuil plus
 * haut, par téléphone toutes adresses confondues. Un tiers ne peut ainsi pas bloquer à lui seul, en
 * quelques essais, le titulaire d'un compte. « Mot de passe oublié » n'est pas concerné et lève le
 * blocage. En mémoire : à revoir si l'API tourne sur plusieurs instances.
 */
@Component
public class LoginLimiter {

    public static final String LOGIN_RATE_LIMITED = "LOGIN_RATE_LIMITED";
    static final String MAX_ATTEMPTS = "security.login.max_attempts";
    static final String WINDOW_MINUTES = "security.login.window_minutes";
    static final String ACCOUNT_MAX_FAILURES = "security.login.account_max_failures";
    static final String ACCOUNT_WINDOW_MINUTES = "security.login.account_window_minutes";
    private static final long MAX_TRACKED_KEYS = 100_000;
    /** Oubli d'un compteur resté inactif ; les fenêtres paramétrées ne doivent pas le dépasser. */
    private static final Duration IDLE_EVICTION = Duration.ofDays(1);
    /** Sépare le compte de l'adresse ; absent des numéros et des adresses e-mail. */
    private static final char SEPARATOR = ' ';

    private record Limit(int capacity, Duration window) {}

    private record Counter(Limit limit, Bucket bucket) {}

    private final SettingService settings;
    private final TimeMeter time;
    private final Cache<String, Counter> byAddress;
    private final Cache<String, Counter> byAccount;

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
        this.byAddress = newCache();
        this.byAccount = newCache();
    }

    /**
     * Réserve un essai avant de vérifier le mot de passe, pour que des essais simultanés ne passent
     * pas tous ; {@link #succeeded} le rend s'il était juste.
     */
    public void attempt(String account, String address) {
        Bucket pair = pairBucket(account, address);
        if (!pair.tryConsume(1)) {
            throw limited();
        }
        if (!accountBucket(account).tryConsume(1)) {
            pair.addTokens(1);
            throw limited();
        }
    }

    /** Un mot de passe juste n'est pas un échec et efface ceux de cette adresse. */
    public void succeeded(String account, String address) {
        byAddress.invalidate(account + SEPARATOR + address);
        accountBucket(account).addTokens(1);
    }

    /** Le titulaire a prouvé son identité autrement : tous les blocages du compte tombent. */
    public void clear(String account) {
        byAccount.invalidate(account);
        byAddress.asMap().keySet().removeIf(key -> key.startsWith(account + SEPARATOR));
    }

    private Bucket pairBucket(String account, String address) {
        return bucket(byAddress, account + SEPARATOR + address, limit(MAX_ATTEMPTS, WINDOW_MINUTES));
    }

    private Bucket accountBucket(String account) {
        return bucket(byAccount, account, limit(ACCOUNT_MAX_FAILURES, ACCOUNT_WINDOW_MINUTES));
    }

    /** Un seuil modifié dans les réglages s'applique aussitôt : le compteur repart avec lui. */
    private Bucket bucket(Cache<String, Counter> counters, String key, Limit limit) {
        return counters.asMap()
                .compute(
                        key,
                        (ignored, current) -> current != null && current.limit().equals(limit)
                                ? current
                                : new Counter(limit, newBucket(limit)))
                .bucket();
    }

    private Limit limit(String capacitySetting, String windowSetting) {
        return new Limit(settings.getInt(capacitySetting), Duration.ofMinutes(settings.getInt(windowSetting)));
    }

    private Cache<String, Counter> newCache() {
        return Caffeine.newBuilder()
                .maximumSize(MAX_TRACKED_KEYS)
                .expireAfterAccess(IDLE_EVICTION)
                .ticker(time::currentTimeNanos)
                .build();
    }

    private Bucket newBucket(Limit limit) {
        return Bucket.builder()
                .addLimit(bandwidth ->
                        bandwidth.capacity(limit.capacity()).refillIntervally(limit.capacity(), limit.window()))
                .withCustomTimePrecision(time)
                .build();
    }

    private static ApiException limited() {
        return new ApiException(
                HttpStatus.TOO_MANY_REQUESTS,
                LOGIN_RATE_LIMITED,
                "Trop de tentatives. Réessayez plus tard ou utilisez « Mot de passe oublié ».");
    }
}
