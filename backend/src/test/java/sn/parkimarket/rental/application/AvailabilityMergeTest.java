package sn.parkimarket.rental.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import sn.parkimarket.rental.infrastructure.AvailabilityRepository.Slot;

/** F-CLI-20 : le calendrier public reçoit des périodes réunies. */
class AvailabilityMergeTest {

    private static Slot slot(String from, String to) {
        return new Slot(Instant.parse("2026-12-" + from + ":00Z"), Instant.parse("2026-12-" + to + ":00Z"));
    }

    @Test
    void overlappingAndTouchingPeriodsAreMergedAndSorted() {
        List<Slot> merged = AvailabilityService.merge(List.of(
                slot("12T10:00", "12T12:00"),
                slot("10T08:00", "10T12:00"),
                slot("10T11:00", "10T14:00"),
                slot("10T14:00", "10T15:00")));

        assertThat(merged).containsExactly(slot("10T08:00", "10T15:00"), slot("12T10:00", "12T12:00"));
    }

    @Test
    void aPeriodInsideAnotherKeepsTheLongerEnd() {
        assertThat(AvailabilityService.merge(List.of(slot("10T08:00", "10T20:00"), slot("10T09:00", "10T10:00"))))
                .containsExactly(slot("10T08:00", "10T20:00"));
    }

    @Test
    void noPeriodGivesNoPeriod() {
        assertThat(AvailabilityService.merge(List.of())).isEmpty();
    }
}
