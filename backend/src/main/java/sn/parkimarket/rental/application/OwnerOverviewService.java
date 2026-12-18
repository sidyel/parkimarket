package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.ParkingCollections;
import sn.parkimarket.rental.domain.MaintenancePeriod;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.MaintenanceRepository;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.vehicle.application.VehicleService;
import sn.parkimarket.vehicle.domain.VehicleStatus;

/** Vue d'ensemble d'un établissement : tableau de bord (F-PRO-60) et planning du parc (F-PRO-30). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OwnerOverviewService {

    static final int MAX_PLANNING_DAYS = 31;
    static final int RECENT_REVIEWS = 3;

    /** Une location qui occupe, ou a occupé, le véhicule. */
    private static final Set<ReservationStatus> OCCUPYING =
            EnumSet.of(ReservationStatus.CONFIRMEE, ReservationStatus.EN_COURS, ReservationStatus.TERMINEE);

    /** Ce que le planning montre : ce qui bloque le calendrier (RG-11), et les locations terminées. */
    private static final Set<ReservationStatus> PLANNED = EnumSet.of(
            ReservationStatus.EN_ATTENTE_PAIEMENT,
            ReservationStatus.EN_ATTENTE_CONFIRMATION,
            ReservationStatus.CONFIRMEE,
            ReservationStatus.EN_COURS,
            ReservationStatus.TERMINEE);

    public record VehicleLine(UUID id, String label, String plate) {}

    /** @param reservation {@code null} pour une maintenance */
    public record Event(
            UUID vehicleId, Instant start, Instant end, Reservation reservation, String clientName, String reason) {}

    public record Planning(LocalDate from, int days, List<VehicleLine> vehicles, List<Event> events) {}

    public record Movement(Reservation reservation, Instant at, String clientName, String vehicle) {}

    /**
     * @param revenue encaissé ce mois ; {@code null} pour un gestionnaire : il n'a pas accès aux finances (matrice 2.1)
     * @param revenueAfterCommission le même, moins la commission au taux figé sur chaque réservation
     * @param occupancyPercent jours de location du mois, sur les jours offerts par le parc
     */
    public record Dashboard(
            Long revenue,
            Long revenueAfterCommission,
            int occupancyPercent,
            int vehicles,
            int availableVehicles,
            List<Movement> departures,
            List<Movement> returns,
            sn.parkimarket.review.application.ReviewService.Summary reviews,
            List<sn.parkimarket.review.application.ReviewService.Item> recentReviews) {}

    private final ParkingAccess parkings;
    private final VehicleService vehicleService;
    private final ReservationRepository reservations;
    private final MaintenanceRepository maintenance;
    private final ParkingCollections collections;
    private final UserService users;
    private final sn.parkimarket.review.application.ReviewService reviews;
    private final Clock clock;

    public Planning planning(UUID userId, UUID parkingId, LocalDate from, int days) {
        if (days < 1 || days > MAX_PLANNING_DAYS) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    ErrorCode.VALIDATION_ERROR,
                    "Le planning couvre de 1 à " + MAX_PLANNING_DAYS + " jours.");
        }
        List<VehicleLine> fleet = fleet(userId, parkingId);
        LocalDate first = from != null ? from : today();
        Instant start = startOf(first);
        Instant end = startOf(first.plusDays(days));
        List<Reservation> booked =
                reservations.findByParkingIdAndStatusInAndStartAtLessThanAndEndAtGreaterThanOrderByStartAt(
                        parkingId, PLANNED, end, start);
        Map<UUID, String> names = names(booked);
        List<Event> events = new java.util.ArrayList<>();
        for (Reservation reservation : booked) {
            events.add(new Event(
                    reservation.getVehicleId(),
                    reservation.getStartAt(),
                    reservation.getEndAt(),
                    reservation,
                    names.get(reservation.getClientId()),
                    null));
        }
        if (!fleet.isEmpty()) {
            for (MaintenancePeriod period :
                    maintenance.findByVehicleIdInAndStartAtLessThanAndEndAtGreaterThanOrderByStartAt(
                            fleet.stream().map(VehicleLine::id).toList(), end, start)) {
                events.add(new Event(
                        period.getVehicleId(), period.getStartAt(), period.getEndAt(), null, null, period.getReason()));
            }
        }
        events.sort(java.util.Comparator.comparing(Event::start));
        return new Planning(first, days, fleet, events);
    }

    public Dashboard dashboard(UUID userId, UUID parkingId) {
        List<VehicleLine> fleet = fleet(userId, parkingId);
        Set<UUID> ids = fleet.stream().map(VehicleLine::id).collect(Collectors.toSet());
        Map<UUID, String> labels = fleet.stream().collect(Collectors.toMap(VehicleLine::id, VehicleLine::label));

        LocalDate today = today();
        YearMonth month = YearMonth.from(today);
        Instant monthStart = startOf(month.atDay(1));
        Instant monthEnd = startOf(month.plusMonths(1).atDay(1));

        List<Reservation> todays =
                reservations.findByParkingIdAndStatusInAndStartAtLessThanAndEndAtGreaterThanOrderByStartAt(
                        parkingId, OCCUPYING, startOf(today.plusDays(1)), startOf(today));
        Map<UUID, String> names = names(todays);
        Function<Instant, Boolean> isToday =
                at -> LocalDate.ofInstant(at, BusinessTime.ZONE).equals(today);
        List<Movement> departures = todays.stream()
                .filter(r -> r.getStatus() != ReservationStatus.TERMINEE && isToday.apply(r.getStartAt()))
                .map(r -> new Movement(r, r.getStartAt(), names.get(r.getClientId()), labels.get(r.getVehicleId())))
                .toList();
        List<Movement> returns = todays.stream()
                .filter(r -> isToday.apply(r.getEndAt()))
                .sorted(java.util.Comparator.comparing(Reservation::getEndAt))
                .map(r -> new Movement(r, r.getEndAt(), names.get(r.getClientId()), labels.get(r.getVehicleId())))
                .toList();

        boolean owner = parkings.ownerOf(parkingId).equals(userId);
        Revenue revenue = owner ? revenue(parkingId, monthStart, monthEnd) : null;
        return new Dashboard(
                revenue == null ? null : revenue.collected(),
                revenue == null ? null : revenue.afterCommission(),
                occupancy(parkingId, ids, month),
                fleet.size(),
                available(parkingId, ids),
                departures,
                returns,
                reviews.summary(parkingId),
                reviews.recent(userId, parkingId, RECENT_REVIEWS));
    }

    private record Revenue(long collected, long afterCommission) {}

    /** Encaissé sur la période, en ligne et en direct, hors frais de service (ils reviennent à la plateforme). */
    private Revenue revenue(UUID parkingId, Instant from, Instant to) {
        List<ParkingCollections.Online> online = collections.online(parkingId, from, to);
        List<ParkingCollections.Cash> cash = collections.cash(parkingId, from, to);
        Set<UUID> ids = new HashSet<>();
        online.forEach(payment -> ids.add(payment.transactionId()));
        cash.forEach(payment -> ids.add(payment.transactionId()));
        Map<UUID, Reservation> paidFor = reservations.findAllById(ids).stream()
                .collect(Collectors.toMap(Reservation::getId, Function.identity()));

        Map<UUID, Long> perReservation = new java.util.HashMap<>();
        cash.forEach(payment -> perReservation.merge(payment.transactionId(), payment.received(), Long::sum));
        for (ParkingCollections.Online payment : online) {
            Reservation reservation = paidFor.get(payment.transactionId());
            long kept = payment.paid() - payment.refunded();
            long fee = reservation == null ? 0 : reservation.getServiceFee();
            // Après un remboursement partiel, la part de frais suit la part gardée, comme à la libération (8.7).
            perReservation.merge(payment.transactionId(), kept * (payment.paid() - fee) / payment.paid(), Long::sum);
        }
        long collected = 0;
        long commission = 0;
        for (var line : perReservation.entrySet()) {
            collected += line.getValue();
            Reservation reservation = paidFor.get(line.getKey());
            if (reservation != null) {
                commission += CommissionCalculator.commission(line.getValue(), reservation.getCommissionRateBp(), null);
            }
        }
        return new Revenue(collected, collected - commission);
    }

    private int occupancy(UUID parkingId, Set<UUID> fleet, YearMonth month) {
        if (fleet.isEmpty()) {
            return 0;
        }
        LocalDate first = month.atDay(1);
        LocalDate last = month.atEndOfMonth();
        Set<String> taken = new HashSet<>();
        for (Reservation reservation :
                reservations.findByParkingIdAndStatusInAndStartAtLessThanAndEndAtGreaterThanOrderByStartAt(
                        parkingId, OCCUPYING, startOf(last.plusDays(1)), startOf(first))) {
            if (!fleet.contains(reservation.getVehicleId())) {
                continue;
            }
            LocalDate day = LocalDate.ofInstant(reservation.getStartAt(), BusinessTime.ZONE);
            // La fin est exclue : une location rendue à minuit n'occupe pas le jour qui commence.
            LocalDate end = LocalDate.ofInstant(reservation.getEndAt().minusSeconds(1), BusinessTime.ZONE);
            for (; !day.isAfter(end); day = day.plusDays(1)) {
                if (!day.isBefore(first) && !day.isAfter(last)) {
                    taken.add(reservation.getVehicleId() + "|" + day);
                }
            }
        }
        return taken.size() * 100 / (fleet.size() * month.lengthOfMonth());
    }

    private int available(UUID parkingId, Set<UUID> fleet) {
        if (fleet.isEmpty()) {
            return 0;
        }
        Instant now = clock.instant();
        Set<UUID> busy = new HashSet<>();
        Set<ReservationStatus> blocking = EnumSet.noneOf(ReservationStatus.class);
        for (ReservationStatus status : ReservationStatus.values()) {
            if (status.blocksCalendar()) {
                blocking.add(status);
            }
        }
        reservations
                .findByParkingIdAndStatusInAndStartAtLessThanAndEndAtGreaterThanOrderByStartAt(
                        parkingId, blocking, now.plusSeconds(1), now)
                .forEach(reservation -> busy.add(reservation.getVehicleId()));
        reservations
                .findByParkingIdAndStatus(parkingId, ReservationStatus.EN_COURS)
                .forEach(reservation -> busy.add(reservation.getVehicleId()));
        maintenance
                .findByVehicleIdInAndStartAtLessThanAndEndAtGreaterThanOrderByStartAt(fleet, now.plusSeconds(1), now)
                .forEach(period -> busy.add(period.getVehicleId()));
        busy.retainAll(fleet);
        return fleet.size() - busy.size();
    }

    /** Les véhicules de l'établissement encore en service. Contrôle aussi l'accès (SEC-03). */
    private List<VehicleLine> fleet(UUID userId, UUID parkingId) {
        return vehicleService.list(userId, parkingId).stream()
                .filter(view -> view.vehicle().getStatus() != VehicleStatus.VENDU
                        && view.vehicle().getStatus() != VehicleStatus.INACTIF)
                .map(view -> new VehicleLine(
                        view.vehicle().getId(),
                        (view.brandName() + " " + view.modelName()).trim(),
                        view.vehicle().getPlateNumber()))
                .toList();
    }

    private Map<UUID, String> names(List<Reservation> list) {
        return users.displayNames(
                list.stream().map(Reservation::getClientId).distinct().toList());
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), BusinessTime.ZONE);
    }

    private static Instant startOf(LocalDate day) {
        return BusinessTime.toInstant(day.atStartOfDay());
    }
}
