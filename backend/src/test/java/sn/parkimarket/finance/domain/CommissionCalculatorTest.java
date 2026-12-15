package sn.parkimarket.finance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import sn.parkimarket.finance.domain.CommissionCalculator.Mixed;
import sn.parkimarket.finance.domain.CommissionCalculator.Online;

/** Exemple chiffré de la section 8.3 : 3 jours à 25 000 FCFA, taux de 10 % (1 000 points de base). */
class CommissionCalculatorTest {

    private static final long TOTAL = 75_000;
    private static final int TEN_PERCENT = 1_000;

    @Test
    void sec8_3_case1_secureOnline() {
        Online split = CommissionCalculator.online(TOTAL, 0, TEN_PERCENT, null);

        assertThat(split.clientPays()).isEqualTo(75_000);
        assertThat(split.commission()).isEqualTo(7_500);
        assertThat(split.ownerPayout()).isEqualTo(67_500);
    }

    @Test
    void sec8_3_case2_directPaymentOwesTheCommission() {
        // Commission créée à l'encaissement, sur le montant réellement reçu (8.4).
        assertThat(CommissionCalculator.commission(75_000, TEN_PERCENT, null)).isEqualTo(7_500);
        // Prix négocié : la commission suit ce qui est reçu.
        assertThat(CommissionCalculator.commission(70_000, TEN_PERCENT, null)).isEqualTo(7_000);
    }

    @Test
    void sec8_3_case3_twentyPercentDepositThenCash() {
        long deposit = CommissionCalculator.depositAmount(TOTAL, 2_000);
        Mixed split = CommissionCalculator.mixed(TOTAL, deposit, TEN_PERCENT, null);

        assertThat(deposit).isEqualTo(15_000);
        assertThat(split.commission()).isEqualTo(7_500);
        assertThat(split.retainedOnDeposit()).isEqualTo(7_500);
        assertThat(split.ownerPayout()).isEqualTo(7_500);
        assertThat(split.dueByOwner()).isZero();
        assertThat(split.cashToOwner()).isEqualTo(60_000);
    }

    @Test
    void sec8_3_aSmallDepositIsRetainedInFullAndTheOwnerOwesTheRest() {
        long deposit = CommissionCalculator.depositAmount(TOTAL, 500);
        Mixed split = CommissionCalculator.mixed(TOTAL, deposit, TEN_PERCENT, null);

        assertThat(deposit).isEqualTo(3_750);
        assertThat(split.retainedOnDeposit()).isEqualTo(3_750);
        assertThat(split.ownerPayout()).isZero();
        assertThat(split.dueByOwner()).isEqualTo(3_750);
        assertThat(split.cashToOwner()).isEqualTo(71_250);
    }

    @Test
    void sec8_3_aDepositAsLargeAsTheTotalLeavesNothingToPayOnTheSpot() {
        Mixed split = CommissionCalculator.mixed(TOTAL, TOTAL, TEN_PERCENT, null);

        assertThat(split.ownerPayout()).isEqualTo(67_500);
        assertThat(split.cashToOwner()).isZero();
        assertThat(split.dueByOwner()).isZero();
    }

    @Test
    void sec8_3_aDepositOutsideTheTotalIsRefused() {
        assertThatThrownBy(() -> CommissionCalculator.mixed(TOTAL, -1, TEN_PERCENT, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CommissionCalculator.mixed(TOTAL, TOTAL + 1, TEN_PERCENT, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sec8_2_theServiceFeeIsPaidByTheClientAndKeptByThePlatformOutsideTheCommissionBase() {
        Online split = CommissionCalculator.online(TOTAL, 1_500, TEN_PERCENT, null);

        assertThat(split.clientPays()).isEqualTo(76_500);
        assertThat(split.serviceFee()).isEqualTo(1_500);
        assertThat(split.commission()).isEqualTo(7_500);
        assertThat(split.ownerPayout()).isEqualTo(67_500);
    }

    @Test
    void sec8_2_theSaleCommissionIsCapped() {
        long cap = 500_000;
        assertThat(CommissionCalculator.commission(10_000_000, 300, cap)).isEqualTo(300_000);
        assertThat(CommissionCalculator.commission(20_000_000, 300, cap)).isEqualTo(500_000);
        assertThat(CommissionCalculator.commission(20_000_000, 300, null)).isEqualTo(600_000);
    }
}
