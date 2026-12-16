package sn.parkimarket.user.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.image.TestImages;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.listing.api.SearchData;
import sn.parkimarket.rental.application.ReservationService;
import sn.parkimarket.rental.application.ReservationService.NewReservation;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.user.application.IdentityService;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** F-CLI-05, F-ADM-12, RG-14, SEC-10 : pièces d'identité, permis, validation et numéros masqués. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class IdentityIT {

    private static final String CLIENT = "+221775700001";
    private static final String ADMIN = "+221775700002";
    private static final String OWNER = "+221775700003";
    private static final String OTHER = "+221775700004";
    private static final String PASSWORD = "Dakar2026";
    private static final String NUMBER = "1234567890123";
    private static final byte[] PDF = "%PDF-1.7 essai".getBytes(StandardCharsets.US_ASCII);
    private static final LocalDate DAY = LocalDate.now(BusinessTime.ZONE).plusDays(30);
    private static final String ME = "/api/v1/me/identity";
    private static final String ADMIN_URL = "/api/v1/admin/identity";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private UserService users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private IdentityService identity;

    @Autowired
    private ReservationService reservations;

    private UUID client;
    private UUID listing;
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

    @BeforeEach
    void data() {
        reset();
        account(CLIENT, "CLIENT");
        account(ADMIN, "ADMIN");
        account(OWNER, "OWNER");
        account(OTHER, "OWNER");
        client = id(CLIENT);
        SearchData.establishment(jdbc, "Dakar", "parc-identite", true);
        SearchData.listing(
                jdbc,
                "parc-identite",
                "Hiace",
                "LOCATION",
                "Toyota Hiace 2020",
                40_000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                null);
        jdbc.sql("UPDATE parkings SET owner_id = :owner")
                .param("owner", id(OWNER))
                .update();
        listing = jdbc.sql("SELECT id FROM listings").query(UUID.class).single();
        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        logs.start();
        root.addAppender(logs);
    }

    @AfterEach
    void reset() {
        ((Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME)).detachAppender(logs);
        jdbc.sql("DELETE FROM notifications").update();
        jdbc.sql("DELETE FROM payments").update();
        jdbc.sql("DELETE FROM reservations").update();
        jdbc.sql("DELETE FROM identity_documents").update();
        SearchData.clear(jdbc);
    }

    @Test
    void rg14_driverDatesAreCheckedAndSaved() throws Exception {
        String token = token(CLIENT);
        mvc.perform(get(ME)).andExpect(status().isUnauthorized());
        mvc.perform(put(ME).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"birthDate\":\"" + LocalDate.now().plusDays(1) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_BIRTH_DATE"));
        mvc.perform(put(ME).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"birthDate\":\"1990-05-01\",\"licenseDate\":\"1989-01-01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LICENSE_DATE"));

        mvc.perform(put(ME).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"birthDate\":\"1990-05-01\",\"licenseDate\":\"2012-06-15\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.birthDate").value("1990-05-01"))
                .andExpect(jsonPath("$.licenseDate").value("2012-06-15"))
                .andExpect(jsonPath("$.verified").value(false));
        // Ce qui n'est pas fourni reste inchangé.
        mvc.perform(put(ME).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"licenseDate\":\"2013-01-01\"}"))
                .andExpect(jsonPath("$.birthDate").value("1990-05-01"))
                .andExpect(jsonPath("$.licenseDate").value("2013-01-01"));
    }

    @Test
    void sec10_aDocumentNumberIsNeverShownInFullNorWrittenAnywhere() throws Exception {
        String token = token(CLIENT);
        String body = upload(token, "CNI", NUMBER, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.maskedNumber").value("•••••••••0123"))
                .andExpect(jsonPath("$.status").value("EN_ATTENTE"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(body).doesNotContain(NUMBER);
        String overview = mvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(overview).doesNotContain(NUMBER).contains("0123");

        String adminToken = token(ADMIN);
        UUID document =
                jdbc.sql("SELECT id FROM identity_documents").query(UUID.class).single();
        mvc.perform(post(ADMIN_URL + "/" + client + "/documents/" + document + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk());
        assertThat(mvc.perform(get(ADMIN_URL + "/" + client).header(HttpHeaders.AUTHORIZATION, adminToken))
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .doesNotContain(NUMBER);

        // Le numéro n'est que dans sa colonne : ni dans l'audit, ni dans les notifications, ni dans les logs.
        assertThat(jdbc.sql("SELECT number FROM identity_documents")
                        .query(String.class)
                        .single())
                .isEqualTo(NUMBER);
        assertThat(jdbc.sql("SELECT count(*) FROM audit_logs a WHERE to_jsonb(a)::text LIKE :n")
                        .param("n", "%" + NUMBER + "%")
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM notifications n WHERE to_jsonb(n)::text LIKE :n")
                        .param("n", "%" + NUMBER + "%")
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(logs.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains(NUMBER));
    }

    @Test
    void f_cli05_theLicenseNeedsAnExpiryAndAnExpiredPieceIsRefused() throws Exception {
        String token = token(CLIENT);
        upload(token, "PERMIS", null, null).andExpect(status().isBadRequest());
        upload(token, "PERMIS", null, LocalDate.now().minusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DOCUMENT_EXPIRED"));
        upload(token, "CNI", null, LocalDate.now().minusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DOCUMENT_EXPIRED"));
        // Une pièce d'identité sans échéance ni numéro est acceptée : rien d'autre n'est obligatoire.
        upload(token, "CNI", null, null).andExpect(status().isCreated());
        upload(token, "PERMIS", null, LocalDate.now().plusYears(3)).andExpect(status().isCreated());
        mvc.perform(multipart(ME + "/documents")
                        .file(new MockMultipartFile("file", "x.exe", "application/octet-stream", new byte[] {1, 2, 3}))
                        .param("type", "CNI")
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void f_adm12_theIdentityIsVerifiedOnlyWithAValidIdAndAValidLicense() throws Exception {
        String token = token(CLIENT);
        String adminToken = token(ADMIN);
        mvc.perform(get(ADMIN_URL + "/pending").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isForbidden());
        mvc.perform(get(ADMIN_URL + "/pending").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.totalElements").value(0));

        upload(token, "PASSEPORT", "AB1234567", null).andExpect(status().isCreated());
        upload(token, "PERMIS", "P-998877", LocalDate.now().plusYears(2)).andExpect(status().isCreated());
        mvc.perform(get(ADMIN_URL + "/pending").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(client.toString()));
        assertThatThrownBy(() -> identity.requireVerified(client, parkingId()))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.getCode()).isEqualTo("IDENTITY_NOT_VERIFIED"));

        UUID passport = documentId("PASSEPORT");
        UUID license = documentId("PERMIS");
        // La consultation du fichier est journalisée (SEC-06) et jamais mise en cache.
        mvc.perform(get(ADMIN_URL + "/" + client + "/documents/" + passport + "/content")
                        .header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF));
        assertThat(jdbc.sql(
                                "SELECT count(*) FROM audit_logs WHERE action = 'DOCUMENT_VIEWED' AND entity_type = 'IDENTITY_DOCUMENT'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);

        decide(adminToken, passport, "approve")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(false));
        decide(adminToken, license, "approve")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true));
        identity.requireVerified(client, parkingId());
        assertThat(identity.isVerified(client)).isTrue();
        assertThat(jdbc.sql("SELECT identity_verified FROM users WHERE phone = :p")
                        .param("p", CLIENT)
                        .query(Boolean.class)
                        .single())
                .isTrue();
        decide(adminToken, license, "approve").andExpect(status().isConflict());
        mvc.perform(get(ADMIN_URL + "/pending").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.totalElements").value(0));

        // Une nouvelle pièce remplace l'ancienne et doit être validée à son tour.
        upload(token, "PERMIS", "P-112233", LocalDate.now().plusYears(5)).andExpect(status().isCreated());
        assertThat(identity.isVerified(client)).isFalse();
        assertThat(jdbc.sql("SELECT count(*) FROM identity_documents WHERE deleted_at IS NOT NULL")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        decide(adminToken, documentId("PERMIS"), "approve")
                .andExpect(jsonPath("$.verified").value(true));

        // Un permis qui arrive à échéance ne compte plus.
        jdbc.sql("UPDATE identity_documents SET expires_on = :d WHERE type = 'PERMIS' AND deleted_at IS NULL")
                .param("d", LocalDate.now().minusDays(1))
                .update();
        assertThat(identity.isVerified(client)).isFalse();
    }

    @Test
    void f_adm12_aRejectedDocumentNeedsAReasonAndWarnsTheClient() throws Exception {
        String token = token(CLIENT);
        String adminToken = token(ADMIN);
        upload(token, "CNI", NUMBER, null).andExpect(status().isCreated());
        UUID document = documentId("CNI");

        mvc.perform(post(ADMIN_URL + "/" + client + "/documents/" + document + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(ADMIN_URL + "/" + client + "/documents/" + document + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("reason", "Photo floue"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documents[0].status").value("REFUSE"))
                .andExpect(jsonPath("$.documents[0].rejectionReason").value("Photo floue"));
        assertThat(jdbc.sql("SELECT count(*) FROM notifications WHERE type = 'IDENTITY_DOCUMENT_REJECTED'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        mvc.perform(delete(ME + "/documents/" + document).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());
        mvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.documents.length()").value(0));
        mvc.perform(delete(ME + "/documents/" + document).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNotFound());
    }

    @Test
    void f_cli05_anEstablishmentSeesTheClientAndTheirPhotoOnlyForAnActiveOrRecentReservation() throws Exception {
        String token = token(CLIENT);
        mvc.perform(multipart("/api/v1/me/photo")
                        .file(new MockMultipartFile("file", "p.png", "image/png", TestImages.png(40, 30)))
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk());
        upload(token, "CNI", NUMBER, null).andExpect(status().isCreated());
        jdbc.sql("UPDATE users SET birth_date = '1990-01-01', license_date = '2015-01-01' WHERE phone = :p")
                .param("p", CLIENT)
                .update();
        UUID reservation = reservations
                .create(new NewReservation(client, listing, at(0, 8), at(1, 8), false, List.of(), PaymentMode.ESPECES))
                .getId();
        String owner = token(OWNER);
        String url = "/api/v1/owner/reservations/" + reservation + "/client";

        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isForbidden());
        // Un autre établissement ne voit rien.
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, token(OTHER))).andExpect(status().isNotFound());

        String seen = mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identity.firstName").value("Awa"))
                .andExpect(jsonPath("$.photo.src").isNotEmpty())
                .andExpect(jsonPath("$.identity.documents[0].maskedNumber").value("•••••••••0123"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(seen).doesNotContain(NUMBER);

        // Une réservation non payée ou refusée ne donne aucun droit ; une terminée récente, si.
        setStatus(reservation, "EN_ATTENTE_PAIEMENT");
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, owner)).andExpect(status().isNotFound());
        setStatus(reservation, "REFUSEE");
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, owner)).andExpect(status().isNotFound());
        setStatus(reservation, "TERMINEE");
        jdbc.sql("UPDATE reservations SET start_at = now() - interval '6 days', end_at = now() - interval '5 days'")
                .update();
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, owner)).andExpect(status().isOk());
        jdbc.sql("UPDATE reservations SET start_at = now() - interval '46 days', end_at = now() - interval '45 days'")
                .update();
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, owner)).andExpect(status().isNotFound());
    }

    @Test
    void f_cli05_anEstablishmentValidatesAtTheCounterEvenWhenTheClientUploadedNothing() throws Exception {
        UUID reservation = confirmedWithoutChauffeur();
        assertThatThrownBy(() -> identity.requireVerified(client, parkingId())).isInstanceOf(ApiException.class);

        counter(token(OTHER), reservation, "CNI", DAY.plusYears(2)).andExpect(status().isNotFound());
        counter(token(CLIENT), reservation, "CNI", DAY.plusYears(2)).andExpect(status().isForbidden());
        counter(token(OWNER), reservation, "CNI", DAY.plusYears(2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verifiedHere").value(true))
                .andExpect(jsonPath("$.identity.verified").value(false))
                .andExpect(jsonPath("$.identity.documents.length()").value(0));

        // Vérifié chez lui seulement, et pas pour la plateforme.
        identity.requireVerified(client, parkingId());
        assertThat(identity.isVerified(client)).isFalse();
        assertThat(identity.isVerified(client, UUID.randomUUID())).isFalse();
        assertThat(jdbc.sql("SELECT identity_verified FROM users WHERE phone = :p")
                        .param("p", CLIENT)
                        .query(Boolean.class)
                        .single())
                .isFalse();
        assertThat(jdbc.sql("SELECT count(*) FROM audit_logs WHERE action = 'IDENTITY_VERIFIED_AT_COUNTER'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        // Le même geste deux fois n'ajoute rien.
        counter(token(OWNER), reservation, "CNI", DAY.plusYears(2)).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT count(*) FROM identity_documents")
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
    }

    @Test
    void f_adm12_aCounterCheckLeavesTheUploadedPiecesToTheAdministrator() throws Exception {
        String token = token(CLIENT);
        upload(token, "CNI", null, null).andExpect(status().isCreated());
        upload(token, "PERMIS", null, LocalDate.now().plusYears(2)).andExpect(status().isCreated());
        UUID cni = documentId("CNI");
        UUID license = documentId("PERMIS");
        UUID reservation = confirmedWithoutChauffeur();

        counter(token(OWNER), reservation, "PASSEPORT", DAY.plusYears(2)).andExpect(status().isOk());

        String adminToken = token(ADMIN);
        mvc.perform(get(ADMIN_URL + "/pending").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].documents.length()").value(2));
        decide(adminToken, cni, "approve").andExpect(status().isOk());
        decide(adminToken, license, "approve").andExpect(jsonPath("$.verified").value(true));
        assertThat(identity.isVerified(client, UUID.randomUUID())).isTrue();

        // Une nouvelle pièce du client ne retire pas ce que l'établissement a vu.
        upload(token, "PERMIS", null, LocalDate.now().plusYears(5)).andExpect(status().isCreated());
        assertThat(identity.isVerified(client)).isFalse();
        assertThat(identity.isVerified(client, parkingId())).isTrue();

        // Une attestation n'est pas une pièce du client : il ne peut pas la supprimer, il n'y a aucun fichier à lire.
        UUID seen = jdbc.sql("SELECT id FROM identity_documents WHERE public_id IS NULL AND type = 'PERMIS'")
                .query(UUID.class)
                .single();
        mvc.perform(delete(ME + "/documents/" + seen).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNotFound());
        mvc.perform(get(ADMIN_URL + "/" + client + "/documents/" + seen + "/content")
                        .header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isNotFound());
        // Le guichet ne voit pas les fichiers : seul l'administrateur les consulte.
        mvc.perform(get(ADMIN_URL + "/" + client + "/documents/" + cni + "/content")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void rg14_theCounterRefusesALicenseExpiringBeforeTheEndAndAReservationNotConfirmed() throws Exception {
        UUID reservation = confirmedWithoutChauffeur();
        String owner = token(OWNER);

        counter(owner, reservation, "CNI", DAY)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LICENSE_EXPIRED"));
        counter(owner, reservation, "PERMIS", DAY.plusYears(2)).andExpect(status().isBadRequest());
        setStatus(reservation, "EN_ATTENTE_CONFIRMATION");
        counter(owner, reservation, "CNI", DAY.plusYears(2)).andExpect(status().isConflict());
        assertThat(identity.isVerified(client, parkingId())).isFalse();
    }

    private UUID confirmedWithoutChauffeur() {
        jdbc.sql("UPDATE users SET birth_date = '1990-01-01', license_date = '2015-01-01' WHERE phone = :p")
                .param("p", CLIENT)
                .update();
        UUID reservation = reservations
                .create(new NewReservation(client, listing, at(0, 8), at(1, 8), false, List.of(), PaymentMode.ESPECES))
                .getId();
        setStatus(reservation, "CONFIRMEE");
        return reservation;
    }

    private ResultActions counter(String token, UUID reservation, String type, LocalDate licenseExpiresOn)
            throws Exception {
        return mvc.perform(post("/api/v1/owner/reservations/" + reservation + "/client/verify")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(
                        Map.of("identityType", type, "licenseExpiresOn", licenseExpiresOn.toString()))));
    }

    private LocalDateTime at(int dayOffset, int hour) {
        return DAY.plusDays(dayOffset).atTime(hour, 0);
    }

    private void setStatus(UUID reservation, String status) {
        jdbc.sql("UPDATE reservations SET status = :s WHERE id = :id")
                .param("s", status)
                .param("id", reservation)
                .update();
    }

    private ResultActions upload(String token, String type, String number, LocalDate expiresOn) throws Exception {
        var request = multipart(ME + "/documents")
                .file(new MockMultipartFile("file", "piece.pdf", "application/pdf", PDF))
                .param("type", type)
                .header(HttpHeaders.AUTHORIZATION, token);
        if (number != null) {
            request.param("number", number);
        }
        if (expiresOn != null) {
            request.param("expiresOn", expiresOn.toString());
        }
        return mvc.perform(request);
    }

    private ResultActions decide(String adminToken, UUID document, String action) throws Exception {
        return mvc.perform(post(ADMIN_URL + "/" + client + "/documents/" + document + "/" + action)
                .header(HttpHeaders.AUTHORIZATION, adminToken));
    }

    private UUID documentId(String type) {
        return jdbc.sql("SELECT id FROM identity_documents WHERE type = :t AND deleted_at IS NULL")
                .param("t", type)
                .query(UUID.class)
                .single();
    }

    private UUID parkingId() {
        return jdbc.sql("SELECT id FROM parkings WHERE slug = 'parc-identite'")
                .query(UUID.class)
                .single();
    }

    private UUID id(String phone) {
        return jdbc.sql("SELECT id FROM users WHERE phone = :p")
                .param("p", phone)
                .query(UUID.class)
                .single();
    }

    private void account(String phone, String role) {
        users.create(new NewAccount("Awa", "Diop", phone, null, passwordEncoder.encode(PASSWORD), true, false));
        jdbc.sql("UPDATE user_roles SET role = :role WHERE user_id = (SELECT id FROM users WHERE phone = :phone)")
                .param("role", role)
                .param("phone", phone)
                .update();
    }

    private String token(String phone) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("identifier", phone, "password", PASSWORD))))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return "Bearer " + json.readTree(body).get("accessToken").asString();
    }
}
