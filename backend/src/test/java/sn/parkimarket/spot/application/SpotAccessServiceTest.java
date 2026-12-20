package sn.parkimarket.spot.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import sn.parkimarket.spot.domain.ParkingSpot;
import sn.parkimarket.spot.domain.SpotSize;
import sn.parkimarket.spot.domain.SpotType;

/** F-PRO-53 : le dépassement se facture à l'heure entamée, au tarif horaire de la place. */
class SpotAccessServiceTest {

    private static final Instant END = Instant.parse("2026-12-25T10:00:00Z");

    @Test
    void noOverstayAtOrBeforeTheEnd() {
        assertThat(SpotAccessService.overstayHours(END, END)).isZero();
        assertThat(SpotAccessService.overstayHours(END, END.minusSeconds(600))).isZero();
    }

    @Test
    void everyStartedHourIsBilled() {
        assertThat(SpotAccessService.overstayHours(END, END.plusSeconds(1))).isEqualTo(1);
        assertThat(SpotAccessService.overstayHours(END, END.plusSeconds(3600))).isEqualTo(1);
        assertThat(SpotAccessService.overstayHours(END, END.plusSeconds(3601))).isEqualTo(2);
        assertThat(SpotAccessService.overstayHours(END, END.plusSeconds(3 * 3600 + 60)))
                .isEqualTo(4);
    }

    private static ParkingSpot spot(Long hour, Long day, Long month) {
        return new ParkingSpot(
                java.util.UUID.randomUUID(),
                java.util.UUID.randomUUID(),
                new ParkingSpot.Details("A1", SpotType.COUVERTE, SpotSize.VOITURE, hour, day, month));
    }

    @Test
    void theHourlyTariffIsTheSpotsOwnWhenItHasOne() {
        assertThat(SpotAccessService.hourlyPrice(spot(500L, 4000L, 60000L))).isEqualTo(500);
    }

    @Test
    void withoutAnHourlyTariffTheDayPriceIsSpreadOver24HoursRoundedUp() {
        assertThat(SpotAccessService.hourlyPrice(spot(null, 4000L, null))).isEqualTo(167);
        assertThat(SpotAccessService.hourlyPrice(spot(null, 4800L, null))).isEqualTo(200);
    }

    @Test
    void withOnlyAMonthlyTariffTheMonthPriceIsSpreadOver720HoursRoundedUp() {
        assertThat(SpotAccessService.hourlyPrice(spot(null, null, 60000L))).isEqualTo(84);
    }
}
