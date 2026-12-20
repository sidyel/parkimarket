package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.image.TestImages;
import sn.parkimarket.vehicle.application.DocumentExpiryService;

/**
 * F-PRO-13, 13.2 : alerte 30 puis 7 jours avant l'expiration de l'assurance ou de la visite technique ; une annonce de
 * location est suspendue si l'assurance est expirée, et revient avec une nouvelle assurance.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class DocumentExpiryIT extends MoneyIT {

    @Autowired
    private DocumentExpiryService expiry;

    private UUID vehicle() {
        return jdbc.sql("SELECT id FROM vehicles").query(UUID.class).single();
    }

    private UUID document(String type, int daysLeft) {
        return jdbc.sql("INSERT INTO vehicle_documents (vehicle_id, type, public_id, content_type, expires_at, status)"
                        + " VALUES (:v, :t, 'parkimarket/documents/x', 'image/jpeg', current_date + :d, 'VALIDE')"
                        + " RETURNING id")
                .param("v", vehicle())
                .param("t", type)
                .param("d", daysLeft)
                .query(UUID.class)
                .single();
    }

    private long notices(String type) {
        return count("SELECT count(*) FROM notifications WHERE type = '" + type + "'");
    }

    private String listingStatus() {
        return jdbc.sql("SELECT status FROM listings").query(String.class).single();
    }

    @Test
    void fPro13_theOwnerIsWarned30DaysThen7DaysBeforeAndEachAlertIsSentOnce() throws Exception {
        UUID insurance = document("ASSURANCE", 30);
        document("VISITE_TECHNIQUE", 90);

        assertThat(expiry.run().alerts()).isEqualTo(1);
        assertThat(notices("VEHICLE_DOCUMENT_EXPIRING")).isEqualTo(1);
        // Une seule fois par seuil.
        assertThat(expiry.run().alerts()).isZero();

        jdbc.sql("UPDATE vehicle_documents SET expires_at = current_date + 7 WHERE id = :id")
                .param("id", insurance)
                .update();
        assertThat(expiry.run().alerts()).isEqualTo(1);
        assertThat(notices("VEHICLE_DOCUMENT_EXPIRING")).isEqualTo(2);
        assertThat(expiry.run().alerts()).isZero();
        // Le propriétaire est celui de l'établissement, et l'annonce reste en ligne.
        assertThat(jdbc.sql("SELECT user_id FROM notifications WHERE type = 'VEHICLE_DOCUMENT_EXPIRING' LIMIT 1")
                        .query(UUID.class)
                        .single())
                .isEqualTo(owner);
        assertThat(listingStatus()).isEqualTo("PUBLIEE");
    }

    @Test
    void fPro13_theThresholdsAreSettings() throws Exception {
        document("VISITE_TECHNIQUE", 45);
        assertThat(expiry.run().alerts()).isZero();
        jdbc.sql("UPDATE settings SET value = '60' WHERE key = 'vehicle.document_alert_first_days'")
                .update();
        try {
            assertThat(expiry.run().alerts()).isEqualTo(1);
        } finally {
            jdbc.sql("UPDATE settings SET value = '30' WHERE key = 'vehicle.document_alert_first_days'")
                    .update();
        }
    }

    @Test
    void fPro13_anExpiredInsuranceSuspendsTheRentalListingAndANewOneBringsItBack() throws Exception {
        document("ASSURANCE", -1);

        var result = expiry.run();
        assertThat(result.expired()).isEqualTo(1);
        assertThat(listingStatus()).isEqualTo("SUSPENDUE");
        assertThat(notices("VEHICLE_DOCUMENT_EXPIRED")).isEqualTo(1);
        // Signalé une seule fois.
        assertThat(expiry.run().expired()).isZero();

        // Une nouvelle assurance valable remet l'annonce en ligne.
        mvc.perform(multipart("/api/v1/owner/vehicles/" + vehicle() + "/documents")
                        .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", TestImages.jpeg(300, 200)))
                        .param("type", "ASSURANCE")
                        .param(
                                "expiresAt",
                                java.time.LocalDate.now().plusDays(200).toString())
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk());
        assertThat(listingStatus()).isEqualTo("PUBLIEE");
    }

    @Test
    void fPro13_anExpiredVisiteTechniqueWarnsButNeverSuspendsAndNoDocumentMeansNoSuspension() throws Exception {
        assertThat(expiry.run().expired()).isZero();
        assertThat(listingStatus()).isEqualTo("PUBLIEE");

        document("VISITE_TECHNIQUE", -3);
        assertThat(expiry.run().expired()).isEqualTo(1);
        assertThat(notices("VEHICLE_DOCUMENT_EXPIRED")).isEqualTo(1);
        assertThat(listingStatus()).isEqualTo("PUBLIEE");
    }

    @Test
    void fPro13_theOwnerCannotPutBackOnlineAListingSuspendedForExpiredInsurance() throws Exception {
        document("ASSURANCE", -1);
        expiry.run();
        assertThat(listingStatus()).isEqualTo("SUSPENDUE");
        UUID id = jdbc.sql("SELECT id FROM listings").query(UUID.class).single();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                "/api/v1/owner/listings/" + id + "/submit")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().is4xxClientError());
        assertThat(listingStatus()).isEqualTo("SUSPENDUE");
    }
}
