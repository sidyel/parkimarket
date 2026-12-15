package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.listing.api.SearchData;
import sn.parkimarket.rental.application.ReservationService;
import sn.parkimarket.rental.application.ReservationService.NewReservation;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;

/** RG-14 : conditions du conducteur d'une location sans chauffeur, demandées dans le parcours de réservation. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ReservationDriverIT {

    private static final LocalDate DAY = LocalDate.now(BusinessTime.ZONE).plusDays(30);

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private UserService users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ReservationService reservations;

    private UUID client;
    private UUID listing;

    @BeforeEach
    void data() {
        reset();
        users.create(
                new NewAccount("Awa", "Diop", "+221775800001", null, passwordEncoder.encode("Dakar2026"), true, false));
        client = jdbc.sql("SELECT id FROM users WHERE phone = '+221775800001'")
                .query(UUID.class)
                .single();
        SearchData.establishment(jdbc, "Dakar", "parc-conducteur", true);
        SearchData.listing(
                jdbc,
                "parc-conducteur",
                "Hiace",
                "LOCATION",
                "Toyota Hiace 2020",
                40_000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                10_000L);
        listing = jdbc.sql("SELECT id FROM listings").query(UUID.class).single();
    }

    @AfterEach
    void reset() {
        jdbc.sql("DELETE FROM reservations").update();
        jdbc.sql("DELETE FROM identity_documents").update();
        SearchData.clear(jdbc);
    }

    @Test
    void rg14_withoutChauffeurTheDatesAreAskedAndSavedOnTheProfile() {
        assertRefused(request(false, null, null), "DRIVER_INFO_REQUIRED");
        assertRefused(request(false, LocalDate.of(1990, 1, 1), null), "DRIVER_INFO_REQUIRED");

        var reservation = reservations.create(request(false, LocalDate.of(1990, 1, 1), LocalDate.of(2015, 1, 1)));
        assertThat(reservation.getReference()).startsWith("RES-");
        assertThat(jdbc.sql("SELECT license_date FROM users WHERE id = :id")
                        .param("id", client)
                        .query(LocalDate.class)
                        .single())
                .isEqualTo(LocalDate.of(2015, 1, 1));
        // Déjà connues : plus rien à redemander.
        assertThat(reservations.create(request(false, null, null, 3)).getId()).isNotNull();
    }

    @Test
    void rg14_theMinimumAgeAndLicenseSeniorityComeFromTheRentalConditions() {
        LocalDate adultSince = DAY.minusYears(21);
        assertRefused(request(false, adultSince.plusDays(1), LocalDate.of(2015, 1, 1)), "DRIVER_TOO_YOUNG");
        assertRefused(request(false, LocalDate.of(1990, 1, 1), DAY.minusYears(2).plusDays(1)), "LICENSE_TOO_RECENT");
        assertThat(reservations
                        .create(request(false, adultSince, DAY.minusYears(2)))
                        .getId())
                .isNotNull();

        // Les seuils de l'établissement l'emportent sur ceux de la plateforme.
        jdbc.sql("""
                INSERT INTO rental_policies (parking_id, min_driver_age, min_license_years)
                SELECT id, 25, 5 FROM parkings WHERE slug = 'parc-conducteur'
                """).update();
        assertRefused(request(false, adultSince, DAY.minusYears(2), 4), "DRIVER_TOO_YOUNG");
        assertRefused(request(false, DAY.minusYears(25), DAY.minusYears(4), 4), "LICENSE_TOO_RECENT");
    }

    @Test
    void rg14_aChauffeurRentalAsksNothingOfTheDriver() {
        assertThat(reservations.create(request(true, null, null)).isWithChauffeur())
                .isTrue();
    }

    @Test
    void rg14_anExpiredLicenseBeforeTheEndOfTheRentalIsRefusedButNoDocumentNeverBlocks() {
        LocalDate birth = LocalDate.of(1990, 1, 1);
        LocalDate license = LocalDate.of(2015, 1, 1);
        // Aucune pièce déposée : la réservation passe, la remise attendra la validation (3.8).
        assertThat(reservations.create(request(false, birth, license)).getId()).isNotNull();

        jdbc.sql("""
                INSERT INTO identity_documents (user_id, type, public_id, content_type, expires_on, status)
                VALUES (:u, 'PERMIS', 'parkimarket/documents/identite/x/y', 'application/pdf', :d, 'EN_ATTENTE')
                """).param("u", client).param("d", DAY.plusDays(5 + 7)).update();
        // Il expire après la fin de la location (J+8) : accepté.
        assertThat(reservations.create(request(false, null, null, 3)).getId()).isNotNull();
        // Il expire avant la fin d'une location plus tardive : refusé.
        assertRefused(
                new NewReservation(
                        client,
                        listing,
                        DAY.plusDays(20).atTime(8, 0),
                        DAY.plusDays(22).atTime(8, 0),
                        false,
                        List.of(),
                        PaymentMode.ESPECES),
                "LICENSE_EXPIRED");
    }

    private NewReservation request(boolean chauffeur, LocalDate birth, LocalDate license) {
        return request(chauffeur, birth, license, 0);
    }

    private NewReservation request(boolean chauffeur, LocalDate birth, LocalDate license, int dayOffset) {
        LocalDateTime start = DAY.plusDays(dayOffset * 2L).atTime(8, 0);
        return new NewReservation(
                client, listing, start, start.plusDays(1), chauffeur, List.of(), PaymentMode.ESPECES, birth, license);
    }

    private void assertRefused(NewReservation request, String code) {
        assertThatThrownBy(() -> reservations.create(request))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.getCode()).isEqualTo(code));
    }
}
