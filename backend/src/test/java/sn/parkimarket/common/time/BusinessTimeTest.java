package sn.parkimarket.common.time;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** RG-02 : saisi à Dakar, stocké en UTC, affiché à Dakar. */
class BusinessTimeTest {

    private static final LocalDateTime TEN = LocalDateTime.parse("2026-12-10T10:00:00");

    @Test
    void rg02_dakarHoursAreStoredAsUtc() {
        // Dakar est à UTC+0 toute l'année : même heure, mais la conversion passe bien par le fuseau.
        assertThat(BusinessTime.toInstant(TEN)).isEqualTo(Instant.parse("2026-12-10T10:00:00Z"));
        assertThat(BusinessTime.ZONE).isEqualTo(ZoneId.of("Africa/Dakar"));
    }

    @Test
    void rg02_theConversionFollowsTheZoneOffset() {
        assertThat(BusinessTime.toInstant(TEN, ZoneId.of("Asia/Tokyo")))
                .isEqualTo(Instant.parse("2026-12-10T01:00:00Z"));
        assertThat(BusinessTime.toInstant(TEN, ZoneId.of("America/New_York")))
                .isEqualTo(Instant.parse("2026-12-10T15:00:00Z"));
    }

    @Test
    void rg02_anInstantIsDisplayedInDakarTime() {
        assertThat(BusinessTime.toLocal(Instant.parse("2026-12-10T10:30:00Z"))).isEqualTo(TEN.plusMinutes(30));
    }
}
