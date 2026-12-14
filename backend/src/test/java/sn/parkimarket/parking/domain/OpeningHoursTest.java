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
        assertThatIllegalArgumentException().isThrownBy(() -> new OpeningHours(1, NOON, EIGHT, false));
        assertThatIllegalArgumentException().isThrownBy(() -> new OpeningHours(1, EIGHT, null, false));
        assertThatIllegalArgumentException().isThrownBy(() -> new OpeningHours(8, EIGHT, NOON, false));
    }

    @Test
    void fPro02_aClosedDayKeepsNoTime() {
        assertThat(new OpeningHours(7, EIGHT, NOON, true).getOpensAt()).isNull();
    }
}
