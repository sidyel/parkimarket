package sn.parkimarket.admin.application;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import sn.parkimarket.admin.domain.Feature;
import sn.parkimarket.admin.domain.Setting;
import sn.parkimarket.admin.infrastructure.SettingRepository;

/**
 * Lecture des drapeaux de fonctionnalités (9.7). Les autres modules passent par ce service pour
 * fermer leur API quand ils sont désactivés. Un drapeau absent vaut « désactivé ».
 */
@Service
@EnableConfigurationProperties(FeatureProperties.class)
public class FeatureService {

    private static final String CACHE_KEY = "features";

    private final SettingRepository settings;
    private final LoadingCache<String, Set<Feature>> cache;

    public FeatureService(SettingRepository settings, FeatureProperties properties, Clock clock) {
        this.settings = settings;
        this.cache = Caffeine.newBuilder()
                .expireAfterWrite(properties.cacheTtl())
                .ticker(() -> Duration.between(Instant.EPOCH, clock.instant()).toNanos())
                .build(key -> loadEnabledFeatures());
    }

    public Set<Feature> enabledFeatures() {
        return cache.get(CACHE_KEY);
    }

    /** Oublie les drapeaux lus : la prochaine lecture interroge la base. */
    public void refresh() {
        cache.invalidateAll();
    }

    public boolean isEnabled(Feature feature) {
        return enabledFeatures().contains(feature);
    }

    private Set<Feature> loadEnabledFeatures() {
        Set<String> enabledKeys =
                settings
                        .findByKeyIn(Arrays.stream(Feature.values())
                                .map(Feature::settingKey)
                                .toList())
                        .stream()
                        .filter(Setting::booleanValue)
                        .map(Setting::getKey)
                        .collect(Collectors.toSet());
        EnumSet<Feature> enabled = EnumSet.noneOf(Feature.class);
        for (Feature feature : Feature.values()) {
            if (enabledKeys.contains(feature.settingKey())) {
                enabled.add(feature);
            }
        }
        return Collections.unmodifiableSet(enabled);
    }
}
