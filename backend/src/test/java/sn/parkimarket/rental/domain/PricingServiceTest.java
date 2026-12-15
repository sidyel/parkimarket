package sn.parkimarket.rental.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import sn.parkimarket.rental.domain.PricingException.Reason;
import sn.parkimarket.rental.domain.PricingService.Band;
import sn.parkimarket.rental.domain.PricingService.OptionPrice;
import sn.parkimarket.rental.domain.PricingService.Quote;
import sn.parkimarket.rental.domain.PricingService.Tariff;

/** RG-12, RG-13, F-CLI-21, F-CLI-22. */
class PricingServiceTest {

    private static final Instant START = Instant.parse("2026-12-10T08:00:00Z");

    private static Tariff tariff(Long week, Long month, Long chauffeur, Long deposit) {
        return new Tariff(25_000, week, month, chauffeur, deposit, 1, 60);
    }

    private static Quote quote(Tariff tariff, Duration length) {
        return PricingService.quote(tariff, START, START.plus(length), false, List.of(), 0);
    }

    @Test
    void sec8_3_threeDaysAt25000() {
        Quote quote = quote(tariff(null, null, null, null), Duration.ofDays(3));

        assertThat(quote.days()).isEqualTo(3);
        assertThat(quote.band()).isEqualTo(Band.DAY);
        assertThat(quote.rentalAmount()).isEqualTo(75_000);
        assertThat(quote.discountAmount()).isZero();
        assertThat(quote.commissionBase()).isEqualTo(75_000);
        assertThat(quote.totalAmount()).isEqualTo(75_000);
    }

    @Test
    void rg12_aStartedSlotOf24HoursIsBilled() {
        Tariff tariff = tariff(null, null, null, null);

        assertThat(quote(tariff, Duration.ofHours(24)).days()).isEqualTo(1);
        assertThat(quote(tariff, Duration.ofHours(24).plusMinutes(1)).days()).isEqualTo(2);
        assertThat(quote(tariff, Duration.ofHours(48)).days()).isEqualTo(2);
        assertThat(quote(tariff, Duration.ofHours(49)).days()).isEqualTo(3);
    }

    @Test
    void rg12_lessThanADayIsBilledOneDay() {
        assertThat(quote(tariff(null, null, null, null), Duration.ofHours(3)).days())
                .isEqualTo(1);
        assertThat(quote(tariff(null, null, null, null), Duration.ofNanos(1)).days())
                .isEqualTo(1);
    }

    @Test
    void rg12_theEndMustBeAfterTheStart() {
        Tariff tariff = tariff(null, null, null, null);

        assertThatThrownBy(() -> PricingService.quote(tariff, START, START, false, List.of(), 0))
                .isInstanceOfSatisfying(
                        PricingException.class, e -> assertThat(e.getReason()).isEqualTo(Reason.INVALID_PERIOD));
        assertThatThrownBy(() -> PricingService.quote(tariff, START, START.minusSeconds(1), false, List.of(), 0))
                .isInstanceOf(PricingException.class);
    }

    @Test
    void rg12_theListingSetsTheMinimumAndTheMaximumNumberOfDays() {
        Tariff tariff = new Tariff(25_000, null, null, null, null, 2, 5);

        assertThatThrownBy(() -> quote(tariff, Duration.ofHours(24)))
                .isInstanceOfSatisfying(
                        PricingException.class, e -> assertThat(e.getReason()).isEqualTo(Reason.BELOW_MIN_DAYS));
        assertThatThrownBy(() -> quote(tariff, Duration.ofDays(5).plusHours(1)))
                .isInstanceOfSatisfying(
                        PricingException.class, e -> assertThat(e.getReason()).isEqualTo(Reason.ABOVE_MAX_DAYS));
        assertThat(quote(tariff, Duration.ofDays(2)).days()).isEqualTo(2);
        assertThat(quote(tariff, Duration.ofDays(5)).days()).isEqualTo(5);
    }

    @Test
    void rg13_theWeeklyPriceAppliesFromSevenDaysAtProrata() {
        Tariff tariff = tariff(140_000L, null, null, null);

        Quote seven = quote(tariff, Duration.ofDays(7));
        assertThat(seven.band()).isEqualTo(Band.WEEK);
        assertThat(seven.rentalAmount()).isEqualTo(175_000);
        assertThat(seven.discountAmount()).isEqualTo(35_000);
        assertThat(seven.commissionBase()).isEqualTo(140_000);

        // 10 jours : 140 000 × 10 / 7 = 200 000.
        Quote ten = quote(tariff, Duration.ofDays(10));
        assertThat(ten.band()).isEqualTo(Band.WEEK);
        assertThat(ten.commissionBase()).isEqualTo(200_000);
        assertThat(ten.discountAmount()).isEqualTo(50_000);
    }

    @Test
    void rg13_lessThanSevenDaysKeepsThePricePerDay() {
        Quote six = quote(tariff(140_000L, 500_000L, null, null), Duration.ofDays(6));

        assertThat(six.band()).isEqualTo(Band.DAY);
        assertThat(six.discountAmount()).isZero();
        assertThat(six.commissionBase()).isEqualTo(150_000);
    }

    @Test
    void rg13_withoutAnyPackagePriceALongRentalKeepsThePricePerDay() {
        Quote quote = quote(tariff(null, null, null, null), Duration.ofDays(10));

        assertThat(quote.band()).isEqualTo(Band.DAY);
        assertThat(quote.commissionBase()).isEqualTo(250_000);
    }

    @Test
    void rg13_theMonthlyPriceAppliesFromThirtyDaysAndWinsOverTheWeeklyOne() {
        Tariff tariff = tariff(140_000L, 500_000L, null, null);

        Quote thirty = quote(tariff, Duration.ofDays(30));
        assertThat(thirty.band()).isEqualTo(Band.MONTH);
        assertThat(thirty.commissionBase()).isEqualTo(500_000);
        assertThat(thirty.discountAmount()).isEqualTo(250_000);

        // 45 jours : 500 000 × 45 / 30 = 750 000.
        assertThat(quote(tariff, Duration.ofDays(45)).commissionBase()).isEqualTo(750_000);
    }

    @Test
    void rg13_withoutAMonthlyPriceTheWeeklyPriceStillApplies() {
        Quote thirty = quote(tariff(140_000L, null, null, null), Duration.ofDays(30));

        assertThat(thirty.band()).isEqualTo(Band.WEEK);
        assertThat(thirty.commissionBase()).isEqualTo(600_000);
    }

    @Test
    void rg13_theProrataIsRoundedDown() {
        // 100 000 × 8 / 7 = 114 285,71…
        Tariff tariff = new Tariff(15_000, 100_000L, null, null, null, 1, 60);

        assertThat(quote(tariff, Duration.ofDays(8)).commissionBase()).isEqualTo(114_285);
    }

    @Test
    void rg13_aPackageDearerThanThePricePerDayIsIgnored() {
        Quote quote = quote(tariff(900_000L, null, null, null), Duration.ofDays(7));

        assertThat(quote.band()).isEqualTo(Band.DAY);
        assertThat(quote.discountAmount()).isZero();
        assertThat(quote.commissionBase()).isEqualTo(175_000);
    }

    @Test
    void f_cli21_theChauffeurIsBilledPerDayAndEntersTheCommissionBase() {
        Tariff tariff = tariff(null, null, 10_000L, null);

        Quote quote = PricingService.quote(tariff, START, START.plus(Duration.ofDays(3)), true, List.of(), 0);

        assertThat(quote.chauffeurAmount()).isEqualTo(30_000);
        assertThat(quote.commissionBase()).isEqualTo(105_000);
        assertThat(quote.totalAmount()).isEqualTo(105_000);
    }

    @Test
    void f_cli21_withoutAChauffeurPriceTheChauffeurCannotBeChosen() {
        Tariff tariff = tariff(null, null, null, null);

        assertThatThrownBy(
                        () -> PricingService.quote(tariff, START, START.plus(Duration.ofDays(1)), true, List.of(), 0))
                .isInstanceOfSatisfying(
                        PricingException.class, e -> assertThat(e.getReason()).isEqualTo(Reason.CHAUFFEUR_UNAVAILABLE));
    }

    @Test
    void f_cli21_optionsArePerDayOrFlat() {
        List<OptionPrice> options =
                List.of(new OptionPrice("Siège enfant", 2_000, true), new OptionPrice("Livraison", 5_000, false));

        Quote quote = PricingService.quote(
                tariff(null, null, null, null), START, START.plus(Duration.ofDays(3)), false, options, 0);

        assertThat(quote.options())
                .extracting("name", "amount")
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Siège enfant", 6_000L),
                        org.assertj.core.groups.Tuple.tuple("Livraison", 5_000L));
        assertThat(quote.optionsAmount()).isEqualTo(11_000);
        assertThat(quote.commissionBase()).isEqualTo(86_000);
    }

    @Test
    void f_cli22_theDepositIsShownApartAndNeverInTheTotal() {
        Quote quote = quote(tariff(null, null, null, 100_000L), Duration.ofDays(3));

        assertThat(quote.deposit()).isEqualTo(100_000);
        assertThat(quote.totalAmount()).isEqualTo(75_000);
        assertThat(quote(tariff(null, null, null, null), Duration.ofDays(3)).deposit())
                .isZero();
    }

    @Test
    void sec8_2_theServiceFeeIsAddedToTheTotalButNotToTheCommissionBase() {
        Quote quote = PricingService.quote(
                tariff(null, null, null, null), START, START.plus(Duration.ofDays(3)), false, List.of(), 200);

        assertThat(quote.serviceFee()).isEqualTo(1_500);
        assertThat(quote.commissionBase()).isEqualTo(75_000);
        assertThat(quote.totalAmount()).isEqualTo(76_500);
    }

    @Test
    void sec8_2_aDiscountLowersTheCommissionBaseAndTheTotal() {
        Quote quote = PricingService.quote(
                tariff(140_000L, null, 10_000L, null),
                START,
                START.plus(Duration.ofDays(7)),
                true,
                List.of(new OptionPrice("GPS", 3_000, false)),
                0);

        // 175 000 + 70 000 + 3 000 − 35 000
        assertThat(quote.commissionBase()).isEqualTo(213_000);
        assertThat(quote.totalAmount()).isEqualTo(213_000);
    }

    @Test
    void theQuoteIsImmutable() {
        Quote quote = PricingService.quote(
                tariff(null, null, null, null),
                START,
                START.plus(Duration.ofDays(1)),
                false,
                List.of(new OptionPrice("GPS", 3_000, false)),
                0);

        assertThatThrownBy(() -> quote.options().add(new PricingService.Line("x", 1)))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
