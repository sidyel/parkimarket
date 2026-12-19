package sn.parkimarket.rental.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import sn.parkimarket.rental.domain.PricingService.ReturnFees;
import sn.parkimarket.rental.domain.PricingService.ReturnReading;
import sn.parkimarket.rental.domain.PricingService.ReturnTerms;

/** RG-15 (retard), RG-16 (kilométrage), RG-17 (frais et commission), carburant et dégâts. */
class ReturnFeesTest {

    private static final Instant END = Instant.parse("2026-12-13T08:00:00Z");

    private static ReturnTerms terms() {
        return new ReturnTerms(25_000, 3, 200, 100L, 2_000L, 59, 8);
    }

    private static ReturnReading reading(Duration late, int endMileage, int endFuel, long damages) {
        return new ReturnReading(END, END.plus(late), 10_000, endMileage, 8, endFuel, damages);
    }

    private static ReturnFees onTime() {
        return PricingService.returnFees(terms(), reading(Duration.ZERO, 10_300, 8, 0));
    }

    // ----- RG-15 -----

    @Test
    void rg15_noFeeBeforeTheEndNorWithinTheTolerance() {
        assertThat(PricingService.returnFees(terms(), reading(Duration.ofHours(-5), 10_300, 8, 0))
                        .late())
                .isZero();
        assertThat(onTime().late()).isZero();
        assertThat(PricingService.returnFees(terms(), reading(Duration.ofMinutes(59), 10_300, 8, 0))
                        .late())
                .isZero();
    }

    @Test
    void rg15_everyStartedHourCostsAnEighthOfTheDailyPrice() {
        // 59 min 01 s : au-delà de la tolérance, une heure entamée.
        var justOver = PricingService.returnFees(
                terms(), reading(Duration.ofMinutes(59).plusSeconds(1), 10_300, 8, 0));
        assertThat(justOver.late()).isEqualTo(3_125);
        assertThat(justOver.lateMinutes()).isEqualTo(59);
        assertThat(PricingService.returnFees(terms(), reading(Duration.ofMinutes(60), 10_300, 8, 0))
                        .late())
                .isEqualTo(3_125);
        // 61 minutes : la deuxième heure est entamée.
        assertThat(PricingService.returnFees(terms(), reading(Duration.ofMinutes(61), 10_300, 8, 0))
                        .late())
                .isEqualTo(6_250);
        assertThat(PricingService.returnFees(terms(), reading(Duration.ofHours(3), 10_300, 8, 0))
                        .late())
                .isEqualTo(9_375);
    }

    @Test
    void rg15_capsAtOneDailyPricePerBlockOf24Hours() {
        // 8 h = exactement un jour ; au-delà, plafonné.
        assertThat(PricingService.returnFees(terms(), reading(Duration.ofHours(8), 10_300, 8, 0))
                        .late())
                .isEqualTo(25_000);
        assertThat(PricingService.returnFees(terms(), reading(Duration.ofHours(20), 10_300, 8, 0))
                        .late())
                .isEqualTo(25_000);
        assertThat(PricingService.returnFees(terms(), reading(Duration.ofHours(24), 10_300, 8, 0))
                        .late())
                .isEqualTo(25_000);
        // Une heure dans la deuxième tranche de 24 h.
        assertThat(PricingService.returnFees(terms(), reading(Duration.ofHours(25), 10_300, 8, 0))
                        .late())
                .isEqualTo(28_125);
        assertThat(PricingService.returnFees(terms(), reading(Duration.ofHours(48), 10_300, 8, 0))
                        .late())
                .isEqualTo(50_000);
        assertThat(PricingService.returnFees(terms(), reading(Duration.ofHours(49), 10_300, 8, 0))
                        .late())
                .isEqualTo(53_125);
    }

    @Test
    void rg15_theToleranceAndTheFractionComeFromTheTerms() {
        var strict = new ReturnTerms(25_000, 3, 200, 100L, 2_000L, 0, 7);
        // 1/7 de 25 000 = 3 571 (arrondi à l'unité inférieure).
        assertThat(PricingService.returnFees(strict, reading(Duration.ofMinutes(1), 10_300, 8, 0))
                        .late())
                .isEqualTo(3_571);
    }

    // ----- RG-16 -----

    @Test
    void rg16_kilometresBeyondTheAllowanceAreCharged() {
        // 3 jours × 200 km = 600 km ; 750 km parcourus : 150 km à 100 FCFA.
        var fees = PricingService.returnFees(terms(), reading(Duration.ZERO, 10_750, 8, 0));
        assertThat(fees.extraKm()).isEqualTo(150);
        assertThat(fees.km()).isEqualTo(15_000);
        // Dans le forfait, ou pile au forfait : rien.
        assertThat(PricingService.returnFees(terms(), reading(Duration.ZERO, 10_600, 8, 0))
                        .km())
                .isZero();
        assertThat(onTime().extraKm()).isZero();
    }

    @Test
    void rg16_withoutAnAllowanceOrAPriceThereIsNoMileageFee() {
        var noAllowance = new ReturnTerms(25_000, 3, null, 100L, 2_000L, 59, 8);
        var noPrice = new ReturnTerms(25_000, 3, 200, null, 2_000L, 59, 8);
        assertThat(PricingService.returnFees(noAllowance, reading(Duration.ZERO, 20_000, 8, 0))
                        .km())
                .isZero();
        assertThat(PricingService.returnFees(noPrice, reading(Duration.ZERO, 20_000, 8, 0))
                        .km())
                .isZero();
    }

    // ----- carburant -----

    @Test
    void fuel_theGapTimesThePricePerEighth() {
        var fees = PricingService.returnFees(terms(), reading(Duration.ZERO, 10_300, 5, 0));
        assertThat(fees.fuelGap()).isEqualTo(3);
        assertThat(fees.fuel()).isEqualTo(6_000);
        // Rendu plus plein : rien.
        var fuller = new ReturnReading(END, END, 10_000, 10_300, 4, 8, 0);
        assertThat(PricingService.returnFees(terms(), fuller).fuel()).isZero();
    }

    @Test
    void fuel_withoutAPricePerEighthThereIsNoFuelFee() {
        var noPrice = new ReturnTerms(25_000, 3, 200, 100L, null, 59, 8);
        var fees = PricingService.returnFees(noPrice, reading(Duration.ZERO, 10_300, 0, 0));
        assertThat(fees.fuelGap()).isEqualTo(8);
        assertThat(fees.fuel()).isZero();
    }

    // ----- RG-17 -----

    @Test
    void rg17_damagesAreInTheTotalButNeverInTheCommissionBase() {
        var fees = PricingService.returnFees(terms(), reading(Duration.ofHours(2), 10_750, 5, 40_000));
        assertThat(fees.late()).isEqualTo(6_250);
        assertThat(fees.km()).isEqualTo(15_000);
        assertThat(fees.fuel()).isEqualTo(6_000);
        assertThat(fees.damages()).isEqualTo(40_000);
        assertThat(fees.commissionable()).isEqualTo(27_250);
        assertThat(fees.total()).isEqualTo(67_250);
        assertThat(onTime().total()).isZero();
    }

    @Test
    void rg17_whatIsWithheldFromTheDepositNeverExceedsIt() {
        var fees = PricingService.returnFees(terms(), reading(Duration.ofHours(2), 10_750, 5, 40_000));
        assertThat(fees.withheldFrom(100_000)).isEqualTo(67_250);
        assertThat(fees.withheldFrom(50_000)).isEqualTo(50_000);
        assertThat(fees.withheldFrom(0)).isZero();
        assertThat(fees.withheldFrom(-5)).isZero();
        assertThat(onTime().withheldFrom(100_000)).isZero();
    }

    // ----- entrées invalides -----

    @Test
    void invalidTermsAreRefused() {
        var reading = reading(Duration.ZERO, 10_300, 8, 0);
        assertThatThrownBy(() -> PricingService.returnFees(new ReturnTerms(-1, 3, 200, 100L, 1L, 59, 8), reading))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PricingService.returnFees(new ReturnTerms(1, 0, 200, 100L, 1L, 59, 8), reading))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PricingService.returnFees(new ReturnTerms(1, 3, 200, 100L, 1L, -1, 8), reading))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PricingService.returnFees(new ReturnTerms(1, 3, 200, 100L, 1L, 59, 0), reading))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void invalidReadingsAreRefused() {
        assertThatThrownBy(() -> PricingService.returnFees(terms(), reading(Duration.ZERO, 9_999, 8, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PricingService.returnFees(terms(), reading(Duration.ZERO, 10_300, 8, -1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PricingService.returnFees(terms(), reading(Duration.ZERO, 10_300, 9, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PricingService.returnFees(terms(), reading(Duration.ZERO, 10_300, -1, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        var badStart = new ReturnReading(END, END, 10_000, 10_300, 9, 8, 0);
        assertThatThrownBy(() -> PricingService.returnFees(terms(), badStart))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
