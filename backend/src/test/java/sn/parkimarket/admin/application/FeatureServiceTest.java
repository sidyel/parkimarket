package sn.parkimarket.admin.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import sn.parkimarket.MutableClock;
import sn.parkimarket.admin.domain.Feature;
import sn.parkimarket.admin.domain.Setting;
import sn.parkimarket.admin.domain.SettingType;
import sn.parkimarket.admin.infrastructure.SettingRepository;

class FeatureServiceTest {

    private static final Duration TTL = Duration.ofSeconds(30);

    private final SettingRepository repository = mock(SettingRepository.class);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-05T10:00:00Z"));
    private final FeatureService service = new FeatureService(repository, new FeatureProperties(TTL), clock);

    @Test
    void enablesOnlyTheFlagsSetToTrue() {
        when(repository.findByKeyIn(anyCollection()))
                .thenReturn(List.of(flag(Feature.PAYMENT_SECURE, "true"), flag(Feature.TENDERS, "false")));

        assertThat(service.enabledFeatures()).containsExactly(Feature.PAYMENT_SECURE);
        assertThat(service.isEnabled(Feature.TENDERS)).isFalse();
    }

    @Test
    void treatsAMissingFlagAsDisabled() {
        when(repository.findByKeyIn(anyCollection())).thenReturn(List.of());

        assertThat(service.enabledFeatures()).isEmpty();
    }

    @Test
    void cachesTheFlagsForAShortTimeThenReadsThemAgain() {
        when(repository.findByKeyIn(anyCollection()))
                .thenReturn(List.of(flag(Feature.PROMOTIONS, "false")))
                .thenReturn(List.of(flag(Feature.PROMOTIONS, "true")));

        assertThat(service.isEnabled(Feature.PROMOTIONS)).isFalse();
        clock.advance(TTL.minusSeconds(1));
        assertThat(service.isEnabled(Feature.PROMOTIONS)).isFalse();
        clock.advance(Duration.ofSeconds(2));
        assertThat(service.isEnabled(Feature.PROMOTIONS)).isTrue();

        verify(repository, times(2)).findByKeyIn(anyCollection());
    }

    private static Setting flag(Feature feature, String value) {
        return new Setting(feature.settingKey(), value, SettingType.BOOLEAN, null);
    }
}
