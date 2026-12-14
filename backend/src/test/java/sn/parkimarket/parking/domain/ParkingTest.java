package sn.parkimarket.parking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Cycle de vie d'un établissement (9.6, F-ADM-11, F-ADM-13). */
class ParkingTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");
    private static final UUID ADMIN = UUID.randomUUID();

    private final Parking parking = Parking.builder()
            .ownerId(UUID.randomUUID())
            .name("Parc")
            .slug("parc")
            .submittedAt(NOW)
            .build();

    @Test
    void fAdm11_aPendingRequestIsApprovedOrRejectedOnly() {
        assertThatIllegalStateException().isThrownBy(() -> parking.suspend("x", ADMIN, NOW));
        assertThatIllegalStateException().isThrownBy(() -> parking.reactivate(ADMIN, NOW));
        assertThatIllegalStateException().isThrownBy(() -> parking.resubmit(NOW));

        parking.reject("Pièce illisible", ADMIN, NOW);

        assertThat(parking.getStatus()).isEqualTo(ParkingStatus.REFUSE);
        assertThat(parking.getStatusReason()).isEqualTo("Pièce illisible");
        assertThatIllegalStateException().isThrownBy(() -> parking.approve(ADMIN, NOW));
    }

    @Test
    void section96_aRejectedRequestGoesBackToReviewAfterCorrection() {
        parking.reject("Pièce illisible", ADMIN, NOW);

        parking.resubmit(NOW.plusSeconds(60));

        assertThat(parking.getStatus()).isEqualTo(ParkingStatus.EN_ATTENTE_VALIDATION);
        assertThat(parking.getStatusReason()).isNull();
        assertThat(parking.getSubmittedAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    void fAdm13_onlyAValidatedEstablishmentIsSuspended() {
        parking.approve(ADMIN, NOW);
        parking.suspend("Plaintes", ADMIN, NOW);

        assertThat(parking.getStatus()).isEqualTo(ParkingStatus.SUSPENDU);
        assertThatIllegalStateException().isThrownBy(() -> parking.suspend("x", ADMIN, NOW));

        parking.reactivate(ADMIN, NOW);
        assertThat(parking.getStatus()).isEqualTo(ParkingStatus.VALIDE);
    }

    @Test
    void fAdm11_theBadgeIsGivenToValidatedEstablishmentsAndCanBeRemoved() {
        assertThatIllegalStateException().isThrownBy(parking::verify);
        parking.approve(ADMIN, NOW);
        parking.verify();
        parking.suspend("Plaintes", ADMIN, NOW);

        parking.unverify();

        assertThat(parking.isVerified()).isFalse();
        assertThatIllegalStateException().isThrownBy(parking::unverify);
    }
}
