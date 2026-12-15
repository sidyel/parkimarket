package sn.parkimarket.common.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** RG-01. */
class MoneyTest {

    @Test
    void rg01_theShareIsRoundedDownToTheUnit() {
        assertThat(Money.share(75_000, 1_000)).isEqualTo(7_500);
        assertThat(Money.share(12_345, 1_000)).isEqualTo(1_234);
        assertThat(Money.share(1, 9_999)).isZero();
        assertThat(Money.share(10_000, 250)).isEqualTo(250);
    }

    @Test
    void rg01_zeroAndFullRatesAreValid() {
        assertThat(Money.share(75_000, 0)).isZero();
        assertThat(Money.share(75_000, Money.FULL_RATE)).isEqualTo(75_000);
    }

    @Test
    void rg01_refusesANegativeAmountAndARateOutsideZeroToOneHundredPercent() {
        assertThatThrownBy(() -> Money.share(-1, 1_000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.share(100, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.share(100, 10_001)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rg01_neverOverflowsSilently() {
        assertThatThrownBy(() -> Money.share(Long.MAX_VALUE, 10_000)).isInstanceOf(ArithmeticException.class);
    }
}
