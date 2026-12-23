package sn.parkimarket.spot.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import sn.parkimarket.spot.application.SpotCancellationTerms.Terms;

/** F-CLI-41, RG-21 : le barème au mois, frontière comprise. */
class SpotCancellationTermsTest {

    private static final Instant START = Instant.parse("2026-12-25T10:00:00Z");
    private final Terms souple = new Terms(24, 100, 50);

    @Test
    void fullRefundUpToAndIncludingTheWindowThenTheReducedShare() {
        assertThat(souple.refundPercent(START, START.minus(Duration.ofHours(48))))
                .isEqualTo(100);
        assertThat(souple.refundPercent(START, START.minus(Duration.ofHours(24))))
                .isEqualTo(100);
        assertThat(souple.refundPercent(START, START.minus(Duration.ofHours(24)).plusSeconds(1)))
                .isEqualTo(50);
        assertThat(souple.refundPercent(START, START.minusSeconds(1))).isEqualTo(50);
    }

    @Test
    void theLastInstantOfTheFullRefundIsTheStartMinusTheWindow() {
        assertThat(souple.fullRefundUntil(START)).isEqualTo(START.minus(Duration.ofHours(24)));
    }
}
