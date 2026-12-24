package sn.parkimarket.rental.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-CLI-27 : transitions d'une demande de prolongation (section 9.6). */
class ReservationExtensionTest {

    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");
    private static final Instant END = Instant.parse("2026-12-26T08:00:00Z");

    private static ReservationExtension extension(boolean online, long supplement) {
        return new ReservationExtension(
                UUID.randomUUID(), END, END.plusSeconds(172_800), 5, supplement, supplement / 10, 1000, online, END);
    }

    @Test
    void fCli27_aNewRequestWaitsForTheEstablishment() {
        assertThat(extension(true, 50_000).getStatus()).isEqualTo(ExtensionStatus.DEMANDEE);
        assertThat(ExtensionStatus.DEMANDEE.isOpen()).isTrue();
        assertThat(ExtensionStatus.APPLIQUEE.isOpen()).isFalse();
    }

    @Test
    void fCli27_anOnlineSupplementWaitsForThePaymentAfterTheAcceptance() {
        ReservationExtension extension = extension(true, 50_000);

        assertThat(extension.accept(NOW, NOW.plusSeconds(1800))).isTrue();

        assertThat(extension.getStatus()).isEqualTo(ExtensionStatus.A_PAYER);
        assertThat(extension.getPaymentExpiresAt()).isEqualTo(NOW.plusSeconds(1800));
        extension.paid(NOW.plusSeconds(60));
        assertThat(extension.getStatus()).isEqualTo(ExtensionStatus.APPLIQUEE);
    }

    @Test
    void fCli27_aDirectOrFreeExtensionIsInForceAtTheAcceptance() {
        ReservationExtension direct = extension(false, 50_000);
        ReservationExtension free = extension(true, 0);

        assertThat(direct.accept(NOW, NOW.plusSeconds(1800))).isFalse();
        assertThat(free.accept(NOW, NOW.plusSeconds(1800))).isFalse();

        assertThat(direct.getStatus()).isEqualTo(ExtensionStatus.APPLIQUEE);
        assertThat(free.getStatus()).isEqualTo(ExtensionStatus.APPLIQUEE);
    }

    @Test
    void fCli27_anUnpaidExtensionIsDropped() {
        ReservationExtension extension = extension(true, 50_000);
        extension.accept(NOW, NOW.plusSeconds(1800));

        extension.unpaid(NOW.plusSeconds(1900));

        assertThat(extension.getStatus()).isEqualTo(ExtensionStatus.NON_PAYEE);
        assertThat(extension.getPaymentExpiresAt()).isNull();
    }

    @Test
    void fCli27_refusalAndExpiryOnlyApplyToARequestStillWaiting() {
        ReservationExtension refused = extension(true, 1);
        refused.refuse(NOW);
        ReservationExtension expired = extension(true, 1);
        expired.expireUnanswered(NOW);

        assertThat(refused.getStatus()).isEqualTo(ExtensionStatus.REFUSEE);
        assertThat(expired.getStatus()).isEqualTo(ExtensionStatus.EXPIREE);
        assertThatThrownBy(() -> refused.accept(NOW, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> expired.refuse(NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> extension(true, 1).paid(NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> extension(true, 1).unpaid(NOW)).isInstanceOf(IllegalStateException.class);
    }
}
