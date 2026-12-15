package sn.parkimarket.listing.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Section 9.6, F-PRO-24, F-ADM-20. */
class ListingTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final UUID ADMIN = UUID.randomUUID();

    @Test
    void fPro24_aVerifiedEstablishmentPublishesAtOnceOthersWaitForModeration() {
        Listing verified = listing();
        verified.submit(true, NOW);
        assertThat(verified.getStatus()).isEqualTo(ListingStatus.PUBLIEE);

        Listing other = listing();
        other.submit(false, NOW);
        assertThat(other.getStatus()).isEqualTo(ListingStatus.EN_MODERATION);
        assertThatThrownBy(() -> other.submit(true, NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void fAdm20_rejectionAndCorrectionKeepTheReason() {
        Listing rejected = listing();
        rejected.submit(false, NOW);
        rejected.reject("Photos floues", ADMIN, NOW);
        assertThat(rejected.getStatus()).isEqualTo(ListingStatus.REFUSEE);
        rejected.edited();
        assertThat(rejected.getStatus()).isEqualTo(ListingStatus.BROUILLON);
        assertThat(rejected.getStatusReason()).isEqualTo("Photos floues");

        Listing corrected = listing();
        corrected.submit(false, NOW);
        corrected.requestCorrection("Prix à vérifier", ADMIN, NOW);
        assertThat(corrected.getStatus()).isEqualTo(ListingStatus.BROUILLON);
        assertThatThrownBy(() -> corrected.approve(ADMIN, NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void section96_anAdministratorSuspensionCanOnlyBeLiftedByAnAdministrator() {
        Listing listing = listing();
        listing.submit(true, NOW);
        listing.suspendByAdmin("Signalement", ADMIN, NOW);

        assertThatThrownBy(() -> listing.submit(true, NOW)).isInstanceOf(IllegalStateException.class);
        listing.reactivate(ADMIN, NOW);
        assertThat(listing.getStatus()).isEqualTo(ListingStatus.PUBLIEE);

        listing.suspendByOwner();
        assertThatThrownBy(() -> listing.reactivate(ADMIN, NOW)).isInstanceOf(IllegalStateException.class);
        listing.submit(false, NOW);
        assertThat(listing.getStatus()).isEqualTo(ListingStatus.EN_MODERATION);
    }

    @Test
    void fPro24_thePublishedVersionStaysUntilTheChangeIsDecided() {
        Listing listing = listing();
        listing.describe("Ancien titre", true, "Ancienne description");
        listing.submit(true, NOW);

        listing.proposeText("Nouveau titre", "Nouvelle description");
        assertThat(listing.getTitle()).isEqualTo("Ancien titre");
        listing.approveText("Généré");
        assertThat(listing.getTitle()).isEqualTo("Nouveau titre");

        listing.proposeText(null, null);
        listing.rejectChange("Numéro de téléphone interdit");
        assertThat(listing.getTitle()).isEqualTo("Nouveau titre");
        assertThat(listing.hasPendingChange()).isFalse();
    }

    @Test
    void anArchivedListingStaysArchived() {
        Listing listing = listing();
        listing.publishPhotos(List.of(UUID.randomUUID()));
        listing.archive();

        assertThatThrownBy(listing::archive).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(listing::edited).isInstanceOf(IllegalStateException.class);
    }

    private static Listing listing() {
        return new Listing(UUID.randomUUID(), UUID.randomUUID(), ListingType.LOCATION, "Titre", "abc234");
    }
}
