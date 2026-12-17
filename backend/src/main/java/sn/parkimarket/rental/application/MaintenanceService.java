package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.rental.domain.MaintenancePeriod;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.MaintenanceRepository;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.vehicle.application.VehicleCalendarLock;
import sn.parkimarket.vehicle.application.VehicleService;

/** Maintenance des véhicules (F-PRO-15) : elle bloque le calendrier comme une réservation (RG-11). */
@Service
@RequiredArgsConstructor
@Transactional
public class MaintenanceService {

    public static final String OVERLAP = "MAINTENANCE_OVERLAP";

    private final MaintenanceRepository maintenance;
    private final ReservationRepository reservations;
    private final VehicleService vehicles;
    private final VehicleCalendarLock calendar;
    private final ParkingAccess parkings;
    private final Clock clock;
    private final sn.parkimarket.user.application.UserService users;

    /** Une réservation qui empêche une maintenance, pour que l'écran y mène. */
    public record Conflict(UUID id, String reference, Instant start, Instant end, String clientName) {}

    @Transactional(readOnly = true)
    public List<MaintenancePeriod> list(UUID ownerId, UUID vehicleId) {
        vehicles.get(ownerId, vehicleId);
        return maintenance.findByVehicleIdOrderByStartAt(vehicleId);
    }

    /** @param start heure saisie à Dakar (RG-02) */
    public MaintenancePeriod create(
            UUID ownerId, UUID vehicleId, LocalDateTime start, LocalDateTime end, String reason) {
        Instant from = instant(start);
        Instant to = instant(end);
        checkPeriod(from, to);
        writable(ownerId, vehicleId);
        calendar.lock(vehicleId);
        checkReservations(vehicleId, from, to);
        return save(new MaintenancePeriod(vehicleId, from, to, clean(reason)));
    }

    public MaintenancePeriod update(
            UUID ownerId, UUID vehicleId, UUID id, LocalDateTime start, LocalDateTime end, String reason) {
        Instant from = instant(start);
        Instant to = instant(end);
        checkPeriod(from, to);
        writable(ownerId, vehicleId);
        calendar.lock(vehicleId);
        MaintenancePeriod period = own(vehicleId, id);
        checkReservations(vehicleId, from, to);
        period.change(from, to, clean(reason));
        return save(period);
    }

    public void delete(UUID ownerId, UUID vehicleId, UUID id) {
        writable(ownerId, vehicleId);
        calendar.lock(vehicleId);
        maintenance.delete(own(vehicleId, id));
    }

    private void writable(UUID ownerId, UUID vehicleId) {
        UUID parkingId = vehicles.get(ownerId, vehicleId).vehicle().getParkingId();
        parkings.require(ownerId, parkingId, true);
    }

    private MaintenancePeriod own(UUID vehicleId, UUID id) {
        return maintenance
                .findById(id)
                .filter(period -> period.getVehicleId().equals(vehicleId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
    }

    private void checkPeriod(Instant from, Instant to) {
        if (!to.isAfter(from) || !to.isAfter(clock.instant())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    ErrorCode.VALIDATION_ERROR,
                    "La fin de la maintenance doit suivre son début et ne pas être passée.");
        }
    }

    /** Une réservation qui bloque le calendrier (marge comprise) empêche la maintenance : le parking l'annule d'abord. */
    private void checkReservations(UUID vehicleId, Instant from, Instant to) {
        var blocking = reservations.blockingReservations(vehicleId, from, to, ReservationStatus.blockingNames());
        if (blocking.isEmpty()) {
            return;
        }
        var names = users.displayNames(blocking.stream()
                .map(reservation -> reservation.getClientId())
                .distinct()
                .toList());
        List<Conflict> conflicts = blocking.stream()
                .map(reservation -> new Conflict(
                        reservation.getId(),
                        reservation.getReference(),
                        reservation.getStartAt(),
                        reservation.getEndAt(),
                        names.get(reservation.getClientId())))
                .toList();
        throw overlap("Des réservations occupent ces dates : "
                        + String.join(
                                ", ",
                                conflicts.stream().map(Conflict::reference).toList())
                        + ".")
                .with("reservations", conflicts);
    }

    private MaintenancePeriod save(MaintenancePeriod period) {
        try {
            return maintenance.saveAndFlush(period);
        } catch (DataIntegrityViolationException ex) {
            throw overlap("Une autre maintenance occupe ces dates.");
        }
    }

    private static Instant instant(LocalDateTime local) {
        return BusinessTime.toInstant(local).truncatedTo(ChronoUnit.MINUTES);
    }

    private static String clean(String reason) {
        return reason == null || reason.isBlank() ? null : reason.strip();
    }

    private static ApiException overlap(String detail) {
        return new ApiException(HttpStatus.CONFLICT, OVERLAP, detail);
    }
}
