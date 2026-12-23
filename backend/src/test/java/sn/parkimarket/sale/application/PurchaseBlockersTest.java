package sn.parkimarket.sale.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import sn.parkimarket.sale.infrastructure.PurchaseHoldRepository;

/** F-CLI-06 : un véhicule tenu pour un achat empêche de supprimer le compte ou de fermer l'établissement. */
class PurchaseBlockersTest {

    private static final UUID ID = UUID.randomUUID();

    @Test
    void anOpenPurchaseBlocksTheAccountAndTheEstablishment() {
        PurchaseHoldRepository holds = mock(PurchaseHoldRepository.class);
        PurchaseBlockers blocker = new PurchaseBlockers(holds);
        assertThat(blocker.reasons(ID)).isEmpty();
        assertThat(blocker.parkingReasons(ID)).isEmpty();

        when(holds.existsByClientIdAndStatusIn(eq(ID), anyList())).thenReturn(true);
        when(holds.existsByParkingIdAndStatusIn(eq(ID), anyList())).thenReturn(true);

        assertThat(blocker.reasons(ID)).containsExactly("OPEN_PURCHASE");
        assertThat(blocker.parkingReasons(ID)).containsExactly("OPEN_PURCHASE");
    }
}
