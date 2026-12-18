package sn.parkimarket.vehicle.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** RG-03, F-PRO-10, F-PRO-12, F-PRO-14. */
class VehicleTest {

    private static final UUID MODEL = UUID.randomUUID();
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);

    @Test
    void rg03_thePlateIsNormalized() {
        assertThat(vehicle("dk-1234 ab", false, null).getPlateNumber()).isEqualTo("DK1234AB");
    }

    @Test
    void rg03_aPlateOrElseAChassisNumberIsRequired() {
        assertThatThrownBy(() -> vehicle(" - ", false, "VF1")).hasMessage("plateNumber");
        assertThatThrownBy(() -> vehicle(null, true, null)).hasMessage("vin");

        Vehicle unregistered = vehicle("ignorée", true, "vf1 abc-123");

        assertThat(unregistered.getPlateNumber()).isNull();
        assertThat(unregistered.getVin()).isEqualTo("VF1ABC123");
    }

    @Test
    void fPro10_aModelFromTheListOrBothNamesTyped() {
        assertThatThrownBy(() -> new Vehicle(UUID.randomUUID(), details(null, "Lada", " ", "DK1", false, null)))
                .hasMessage("modelName");

        Vehicle typed = new Vehicle(UUID.randomUUID(), details(null, " Lada ", "Niva", "DK1", false, null));
        typed.attachModel(MODEL, null, (short) 5);

        assertThat(typed.getModelId()).isEqualTo(MODEL);
        assertThat(typed.getBrandName()).isNull();
        assertThat(typed.getSeats()).isEqualTo((short) 5);
        assertThatThrownBy(() -> typed.attachModel(MODEL, null, null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void fPro14_onlyAvailableInactiveAndSoldAreSetByHand() {
        Vehicle vehicle = vehicle("DK1", false, null);

        vehicle.changeStatus(VehicleStatus.INACTIF);
        // RG-32 : « vendu » ne se règle plus à la main, il vient d'une conclusion de vente (ou de F-PRO-43).
        assertThatThrownBy(() -> vehicle.changeStatus(VehicleStatus.VENDU)).isInstanceOf(IllegalStateException.class);
        vehicle.sell();
        assertThat(vehicle.getStatus()).isEqualTo(VehicleStatus.VENDU);

        for (VehicleStatus computed :
                List.of(VehicleStatus.LOUE, VehicleStatus.RESERVE_ACHAT, VehicleStatus.EN_MAINTENANCE)) {
            assertThatThrownBy(() -> vehicle.changeStatus(computed)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void fPro12_theBadgeNeedsTheThreeDocumentsVerifiedAndCurrent() {
        VehicleDocument card = verified(VehicleDocumentType.CARTE_GRISE, null);
        VehicleDocument insurance = verified(VehicleDocumentType.ASSURANCE, TODAY);
        VehicleDocument inspection = verified(VehicleDocumentType.VISITE_TECHNIQUE, TODAY.plusDays(30));
        VehicleDocument pending = document(VehicleDocumentType.VISITE_TECHNIQUE, TODAY.plusDays(30));

        assertThat(VehicleDocument.allVerified(List.of(card, insurance, inspection), TODAY))
                .isTrue();
        assertThat(VehicleDocument.allVerified(List.of(card, insurance, pending), TODAY))
                .isFalse();
        // Il disparaît le lendemain de l'expiration.
        assertThat(VehicleDocument.allVerified(List.of(card, insurance, inspection), TODAY.plusDays(1)))
                .isFalse();
        assertThatThrownBy(card::approve).isInstanceOf(IllegalStateException.class);
    }

    private static VehicleDocument document(VehicleDocumentType type, LocalDate expiresAt) {
        return new VehicleDocument(UUID.randomUUID(), type, "id", "application/pdf", expiresAt);
    }

    private static VehicleDocument verified(VehicleDocumentType type, LocalDate expiresAt) {
        VehicleDocument document = document(type, expiresAt);
        document.approve();
        return document;
    }

    private static Vehicle vehicle(String plate, boolean unregistered, String vin) {
        return new Vehicle(UUID.randomUUID(), details(MODEL, null, null, plate, unregistered, vin));
    }

    private static Vehicle.Details details(
            UUID model, String brand, String name, String plate, boolean unregistered, String vin) {
        return new Vehicle.Details(
                model,
                brand,
                name,
                null,
                null,
                null,
                plate,
                unregistered,
                vin,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                Set.of());
    }
}
