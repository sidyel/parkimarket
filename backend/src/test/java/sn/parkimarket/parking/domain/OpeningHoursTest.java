package sn.parkimarket.parking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalTime;
import org.junit.jupiter.api.Test;

/** F-PRO-02 : horaires par jour. */
class OpeningHoursTest {

    private static final LocalTime EIGHT = LocalTime.of(8, 0);
    private static final LocalTime NOON = LocalTime.of(12, 0);

    @Test
    void fPro02_anOpenDayOpensBeforeItCloses() {
        assertThatIllegalArgumentException().isThrownBy(() -> new OpeningHours(1, NOON, EIGHT, false, false));
        assertThatIllegalArgumentException().isThrownBy(() -> new OpeningHours(1, EIGHT, null, false, false));
        assertThatIllegalArgumentException().isThrownBy(() -> new OpeningHours(8, EIGHT, NOON, false, false));
    }

    @Test
    void fPro02_aClosedDayKeepsNoTime() {
        assertThat(new OpeningHours(7, EIGHT, NOON, true, false).getOpensAt()).isNull();
    }

    @Test
    void fPro02_aDayCanBeOpenAroundTheClock() {
        assertThat(new OpeningHours(6, EIGHT, NOON, false, true).getOpensAt()).isNull();
        assertThatIllegalArgumentException().isThrownBy(() -> new OpeningHours(6, null, null, true, true));
    }
}
