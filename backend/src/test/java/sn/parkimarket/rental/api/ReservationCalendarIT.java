package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.finance.application.CommissionRateService;
import sn.parkimarket.finance.domain.CommissionType;
import sn.parkimarket.listing.api.SearchData;
import sn.parkimarket.rental.application.MaintenanceService;
import sn.parkimarket.rental.application.ReservationService;
import sn.parkimarket.rental.application.ReservationService.NewReservation;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;

/** RG-02, RG-10, RG-11, F-PRO-15 : un calendrier sans double réservation, sous charge concurrente. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ReservationCalendarIT {

    private static final LocalDate DAY = LocalDate.now(BusinessTime.ZONE).plusDays(30);

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private UserService users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ReservationService reservations;

    @Autowired
    private MaintenanceService maintenance;

    @Autowired
    private CommissionRateService rates;

    private UUID client;
    private UUID listing;
    private UUID vehicle;
    private UUID parking;
    private UUID owner;

    @BeforeEach
    void data() {
        reset();
        users.create(
                new NewAccount("Awa", "Diop", "+221775500001", null, passwordEncoder.encode("Dakar2026"), true, false));
        jdbc.sql("UPDATE users SET birth_date = '1990-01-01', license_date = '2015-01-01'")
                .update();
        client = jdbc.sql("SELECT id FROM users WHERE phone = '+221775500001'")
                .query(UUID.class)
                .single();
        SearchData.establishment(jdbc, "Dakar", "parc-calendrier", true);
        SearchData.listing(
                jdbc,
                "parc-calendrier",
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
        vehicle = jdbc.sql("SELECT vehicle_id FROM listings").query(UUID.class).single();
        parking = jdbc.sql("SELECT id FROM parkings WHERE slug = 'parc-calendrier'")
                .query(UUID.class)
                .single();
        owner = jdbc.sql("SELECT owner_id FROM parkings WHERE slug = 'parc-calendrier'")
                .query(UUID.class)
                .single();
    }

    @AfterEach
    void reset() {
        jdbc.sql("DELETE FROM reservations").update();
        jdbc.sql("DELETE FROM maintenance_periods").update();
        jdbc.sql("DELETE FROM commission_rates").update();
        SearchData.clear(jdbc);
        jdbc.sql("DELETE FROM audit_logs").update();
        jdbc.sql("""
                INSERT INTO commission_rates (transaction_type, rate_bp, cap, valid_from) VALUES
                    ('LOCATION', 1000, NULL, '2000-01-01T00:00:00Z'),
                    ('PLACE', 1000, NULL, '2000-01-01T00:00:00Z'),
                    ('VENTE', 300, 500000, '2000-01-01T00:00:00Z'),
                    ('SERVICE_FEE', 0, NULL, '2000-01-01T00:00:00Z'),
                    ('IMPORT', 500, NULL, '2000-01-01T00:00:00Z')
                """).update();
    }

    @Test
    void rg10_nSimultaneousReservationsOnTheSamePeriodOnlyOneWins() throws Exception {
        int attempts = 8;
        CyclicBarrier start = new CyclicBarrier(attempts);
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        List<Future<Object>> results = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            results.add(pool.submit(() -> {
                start.await();
                try {
                    return reservations.create(request(at(0, 8), at(2, 18)));
                } catch (ApiException ex) {
                    return ex;
                }
            }));
        }
        pool.shutdown();

        int won = 0;
        for (Future<Object> result : results) {
            Object outcome = result.get();
            if (outcome instanceof Reservation) {
                won++;
            } else {
                ApiException refused = (ApiException) outcome;
                assertThat(refused.getCode()).isEqualTo("RESERVATION_OVERLAP");
                assertThat(refused.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            }
        }
        assertThat(won).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM reservations")).isEqualTo(1);
    }

    @Test
    void rg10_aReservationAndAMaintenanceAtTheSameTimeOnlyOneWins() throws Exception {
        for (int round = 0; round < 10; round++) {
            jdbc.sql("DELETE FROM reservations").update();
            jdbc.sql("DELETE FROM maintenance_periods").update();
            CyclicBarrier start = new CyclicBarrier(2);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            Callable<Object> booking = () -> {
                start.await();
                try {
                    return reservations.create(request(at(1, 9), at(1, 17)));
                } catch (ApiException ex) {
                    return ex;
                }
            };
            Callable<Object> repair = () -> {
                start.await();
                try {
                    return maintenance.create(owner, vehicle, at(1, 10), at(1, 15), "Vidange");
                } catch (ApiException ex) {
                    return ex;
                }
            };
            Future<Object> first = pool.submit(booking);
            Future<Object> second = pool.submit(repair);
            pool.shutdown();

            Object reserved = first.get();
            Object repaired = second.get();
            boolean reservationWon = reserved instanceof Reservation;
            boolean maintenanceWon = !(repaired instanceof ApiException);
            assertThat(reservationWon ^ maintenanceWon)
                    .as("tour %d : une seule gagne", round)
                    .isTrue();
            assertThat(count("SELECT count(*) FROM reservations") + count("SELECT count(*) FROM maintenance_periods"))
                    .isEqualTo(1);
            if (!reservationWon) {
                assertThat(((ApiException) reserved).getCode()).isEqualTo("RESERVATION_OVERLAP");
            } else {
                assertThat(((ApiException) repaired).getCode()).isEqualTo("MAINTENANCE_OVERLAP");
            }
        }
    }

    @Test
    void rg10_thePreparationMarginIsPartOfTheOverlap() {
        Reservation first = reservations.create(request(at(0, 8), at(0, 12)));
        assertThat(first.blockedUntil()).isEqualTo(BusinessTime.toInstant(at(0, 14)));

        assertRefused(request(at(0, 13), at(0, 18)));
        assertRefused(request(at(0, 6), at(0, 8).plusMinutes(1)));
        // La marge se termine à 14 h exactement : une location peut commencer à ce moment.
        assertThat(reservations.create(request(at(0, 14), at(0, 18))).getStatus())
                .isNotNull();
        assertThat(count(
                        "SELECT count(*) FROM reservations WHERE upper(period) = :t",
                        BusinessTime.toInstant(at(0, 14))))
                .isEqualTo(1);
    }

    @Test
    void rg10_changingTheMarginNeverChangesExistingReservations() {
        Reservation first = reservations.create(request(at(0, 8), at(0, 12)));

        jdbc.sql("""
                INSERT INTO rental_policies (parking_id, min_driver_age, min_license_years, preparation_margin_minutes)
                VALUES (:parking, 21, 2, 600)
                """).param("parking", parking).update();

        assertThat(count("SELECT preparation_margin_minutes FROM reservations WHERE id = :id", first.getId()))
                .isEqualTo(120);
        assertThat(jdbc.sql("SELECT upper(period) FROM reservations WHERE id = :id")
                        .param("id", first.getId())
                        .query(Instant.class)
                        .single())
                .isEqualTo(BusinessTime.toInstant(at(0, 14)));
        // La nouvelle marge ne s'applique qu'aux nouvelles réservations.
        Reservation second = reservations.create(request(at(1, 8), at(1, 12)));
        assertThat(second.getPreparationMarginMinutes()).isEqualTo(600);
        assertThat(second.blockedUntil()).isEqualTo(BusinessTime.toInstant(at(1, 22)));
    }

    @Test
    void rg11_onlyTheFourActiveStatusesBlockTheCalendar() {
        Reservation first = reservations.create(request(at(0, 8), at(0, 12)));

        for (ReservationStatus status : ReservationStatus.values()) {
            jdbc.sql("UPDATE reservations SET status = :s WHERE id = :id")
                    .param("s", status.name())
                    .param("id", first.getId())
                    .update();
            if (status.blocksCalendar()) {
                assertRefused(request(at(0, 9), at(0, 11)));
            } else {
                Reservation other = reservations.create(request(at(0, 9), at(0, 11)));
                jdbc.sql("DELETE FROM reservations WHERE id = :id")
                        .param("id", other.getId())
                        .update();
            }
        }
        assertThat(ReservationStatus.blockingNames())
                .containsExactly("CONFIRMEE", "EN_ATTENTE_CONFIRMATION", "EN_ATTENTE_PAIEMENT", "EN_COURS");
    }

    @Test
    void rg11_aMaintenancePeriodBlocksTheCalendarAndAFreedPeriodDoesNot() {
        UUID id = maintenance.create(owner, vehicle, at(3, 8), at(3, 18), null).getId();
        assertRefused(request(at(3, 10), at(3, 12)));
        // La marge d'une location qui précède la maintenance compte aussi.
        assertRefused(request(at(2, 20), at(3, 8).minusMinutes(30)));

        maintenance.delete(owner, vehicle, id);
        assertThat(reservations.create(request(at(3, 10), at(3, 12))).getReference())
                .startsWith("RES-");
    }

    @Test
    void rg10_aMaintenanceCannotCoverAnActiveReservation() {
        Reservation first = reservations.create(request(at(0, 8), at(0, 12)));

        assertThatThrownBy(() -> maintenance.create(owner, vehicle, at(0, 13), at(0, 20), null))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("MAINTENANCE_OVERLAP");
                    assertThat(e.getMessage()).contains(first.getReference());
                });
        jdbc.sql("UPDATE reservations SET status = 'ANNULEE_CLIENT'").update();
        assertThat(maintenance
                        .create(owner, vehicle, at(0, 13), at(0, 20), null)
                        .getId())
                .isNotNull();
    }

    @Test
    void rg02_hoursTypedInDakarAreStoredInUtc() {
        Reservation first = reservations.create(request(at(0, 10), at(2, 10)));

        assertThat(first.getStartAt()).isEqualTo(Instant.parse(DAY + "T10:00:00Z"));
        assertThat(first.getEndAt()).isEqualTo(Instant.parse(DAY.plusDays(2) + "T10:00:00Z"));
        assertThat(BusinessTime.toLocal(first.getStartAt())).isEqualTo(at(0, 10));
    }

    @Test
    void rg12_theReservationFreezesTheQuote() {
        Reservation first = reservations.create(request(at(0, 8), at(2, 8)));

        assertThat(first.getDays()).isEqualTo(2);
        assertThat(first.getBaseAmount()).isEqualTo(80_000);
        assertThat(first.getTotalAmount()).isEqualTo(80_000);
        assertThat(first.getDepositAmount()).isZero();
        assertThat(first.getReference()).matches("RES-\\d{4}-\\d{6}");
        assertThat(first.getStatus()).isEqualTo(ReservationStatus.CONFIRMEE);
        assertThat(reservations
                        .create(new NewReservation(
                                client, listing, at(5, 8), at(6, 8), true, List.of(), PaymentMode.EN_LIGNE))
                        .getStatus())
                .isEqualTo(ReservationStatus.EN_ATTENTE_PAIEMENT);
    }

    @Test
    void sec8_2_aRateChangeNeverTouchesExistingReservations() {
        Reservation before = reservations.create(request(at(0, 8), at(2, 8)));
        assertThat(before.getCommissionRateBp()).isEqualTo(1_000);

        rates.create(CommissionType.LOCATION, null, 1_800, null, null, "127.0.0.1");

        Reservation after = reservations.create(request(at(5, 8), at(7, 8)));
        assertThat(after.getCommissionRateBp()).isEqualTo(1_800);
        // La réservation d'avant garde son taux, son montant et la référence de son taux d'origine.
        assertThat(jdbc.sql("SELECT commission_rate_bp FROM reservations WHERE id = :id")
                        .param("id", before.getId())
                        .query(Integer.class)
                        .single())
                .isEqualTo(1_000);
        assertThat(jdbc.sql("""
                                SELECT c.rate_bp FROM reservations r JOIN commission_rates c ON c.id = r.commission_rate_id
                                WHERE r.id = :id
                                """)
                        .param("id", before.getId())
                        .query(Integer.class)
                        .single())
                .isEqualTo(1_000);
        assertThat(count("SELECT total_amount FROM reservations WHERE id = :id", before.getId()))
                .isEqualTo(80_000);
        assertThat(rates.resolve(CommissionType.LOCATION, null).rateBp()).isEqualTo(1_800);
    }

    @Test
    void rg12_refusesAnInvalidRequest() {
        assertThatThrownBy(() -> reservations.create(request(at(-40, 8), at(-38, 8))))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.getCode()).isEqualTo("INVALID_PERIOD"));
        assertThatThrownBy(() -> reservations.create(request(at(1, 8), at(1, 8))))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.getCode()).isEqualTo("INVALID_PERIOD"));
        assertThatThrownBy(() -> reservations.create(request(at(1, 8), at(40, 8))))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.getCode()).isEqualTo("ABOVE_MAX_DAYS"));
        assertThatThrownBy(() -> reservations.create(new NewReservation(
                        client, listing, at(1, 8), at(2, 8), false, List.of(3), PaymentMode.ESPECES)))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.getCode()).isEqualTo("INVALID_OPTION"));
        assertThatThrownBy(() -> reservations.create(new NewReservation(
                        client, UUID.randomUUID(), at(1, 8), at(2, 8), false, List.of(), PaymentMode.ESPECES)))
                .isInstanceOfSatisfying(
                        ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThat(count("SELECT count(*) FROM reservations")).isZero();
    }

    private LocalDateTime at(int dayOffset, int hour) {
        return DAY.plusDays(dayOffset).atTime(hour, 0);
    }

    private NewReservation request(LocalDateTime start, LocalDateTime end) {
        return new NewReservation(client, listing, start, end, false, List.of(), PaymentMode.ESPECES);
    }

    private void assertRefused(NewReservation request) {
        assertThatThrownBy(() -> reservations.create(request)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getCode()).isEqualTo("RESERVATION_OVERLAP");
            assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        });
    }

    private long count(String sql, Object... params) {
        var spec = jdbc.sql(sql);
        if (params.length > 0) {
            spec = spec.param(
                    params[0] instanceof UUID ? "id" : "t",
                    params[0] instanceof Instant instant
                            ? java.time.OffsetDateTime.ofInstant(instant, java.time.ZoneOffset.UTC)
                            : params[0]);
        }
        return spec.query(Number.class).single().longValue();
    }
}
