package sn.parkimarket.payment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import sn.parkimarket.payment.infrastructure.RefundRepository;

/** F-CLI-06 : tant que la plateforme doit un remboursement, le compte reste ouvert. */
class RefundBlockerTest {

    @Test
    void anUnpaidRefundBlocks() {
        UUID id = UUID.randomUUID();
        RefundRepository refunds = mock(RefundRepository.class);
        RefundBlocker blocker = new RefundBlocker(refunds);
        assertThat(blocker.reasons(id)).isEmpty();

        when(refunds.unpaidFor(id)).thenReturn(true);

        assertThat(blocker.reasons(id)).containsExactly("MONEY_OWED_TO_YOU");
    }
}
