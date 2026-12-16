package sn.parkimarket.rental.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** 9.3 : barème d'annulation, calculé par rapport à l'heure de début. Les valeurs viennent des réglages. */
class CancellationScaleTest {

    private static final Instant START = Instant.parse("2026-12-20T08:00:00Z");

    private static Instant before(Duration duration) {
        return START.minus(duration);
    }

    @Test
    void souple_fullRefundUpTo24HoursBeforeThenHalf() {
        CancellationScale scale = new CancellationScale(24, 100, 50);
        assertThat(scale.refundPercent(START, before(Duration.ofHours(25)))).isEqualTo(100);
        assertThat(scale.refundPercent(START, before(Duration.ofHours(24)))).isEqualTo(100);
        assertThat(scale.refundPercent(START, before(Duration.ofHours(23)))).isEqualTo(50);
        assertThat(scale.refundPercent(START, START.plusSeconds(60))).isEqualTo(50);
    }

    @Test
    void moderee_fullRefundUpTo5DaysBeforeThenHalf() {
        CancellationScale scale = new CancellationScale(120, 100, 50);
        assertThat(scale.refundPercent(START, before(Duration.ofDays(5)))).isEqualTo(100);
        assertThat(scale.refundPercent(START, before(Duration.ofDays(5)).plusSeconds(1)))
                .isEqualTo(50);
    }

    @Test
    void stricte_halfUpTo7DaysBeforeThenNothing() {
        CancellationScale scale = new CancellationScale(168, 50, 0);
        assertThat(scale.refundPercent(START, before(Duration.ofDays(8)))).isEqualTo(50);
        assertThat(scale.refundPercent(START, before(Duration.ofDays(7)))).isEqualTo(50);
        assertThat(scale.refundPercent(START, before(Duration.ofDays(6)))).isZero();
    }
}
