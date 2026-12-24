package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.listing.application.ListingViewCounter;
import sn.parkimarket.listing.infrastructure.ListingViewRepository.PerDay;
import sn.parkimarket.listing.infrastructure.ListingViewRepository.PerListing;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.review.application.ReviewService;
import sn.parkimarket.vehicle.application.VehicleService;

/**
 * F-PRO-65 : statistiques d'un établissement sur une période (par défaut le mois en cours, comme le tableau de bord).
 * Les revenus ont la même définition que le tableau de bord ({@link RentalRevenue}) et n'existent jamais pour un
 * gestionnaire (matrice 2.1).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OwnerStatsService {

    /** Une location faite : elle a occupé, ou occupe, le véhicule. */
    private static final Set<ReservationStatus> RENTED = EnumSet.of(
            ReservationStatus.CONFIRMEE,
            ReservationStatus.EN_COURS,
            ReservationStatus.TERMINEE,
            ReservationStatus.EN_LITIGE);

    private static final Set<ReservationStatus> CANCELLED =
            EnumSet.of(ReservationStatus.ANNULEE_CLIENT, ReservationStatus.ANNULEE_PARKING);

    /** @param revenue {@code null} pour un gestionnaire */
    public record VehicleLine(
            UUID vehicleId, String label, String plate, int rentals, int cancellations, Long revenue) {}

    public record Stats(
            LocalDate from,
            LocalDate to,
            int rentals,
            int cancellations,
            int cancellationPercent,
            ReviewService.Summary reviews,
            Long revenue,
            Long revenueAfterCommission,
            List<VehicleLine> vehicles,
            long totalViews,
            List<PerListing> listings,
            List<PerDay> viewsPerDay) {}

    private final ParkingAccess parkings;
    private final VehicleService vehicleService;
    private final ReservationRepository reservations;
    private final RentalRevenue rentalRevenue;
    private final ListingViewCounter viewCounter;
    private final ReviewService reviews;
    private final SettingService settings;
    private final Clock clock;

    /** @param from {@code null} : le premier jour du mois en cours ; @param to {@code null} : son dernier jour */
    public Stats stats(UUID userId, UUID parkingId, LocalDate from, LocalDate to) {
        parkings.require(userId, parkingId, false);
        LocalDate today = LocalDate.ofInstant(clock.instant(), BusinessTime.ZONE);
        YearMonth month = YearMonth.from(today);
        LocalDate first = from != null ? from : month.atDay(1);
        LocalDate last = to != null ? to : month.atEndOfMonth();
        int maxDays = settings.getInt("stats.max_days");
        if (last.isBefore(first) || first.plusDays(maxDays).isBefore(last)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    ErrorCode.VALIDATION_ERROR,
                    "La période va de la date de début à une date de fin postérieure, sur " + maxDays
                            + " jours au plus.");
        }
        var start = BusinessTime.toInstant(first.atStartOfDay());
        var end = BusinessTime.toInstant(last.plusDays(1).atStartOfDay());

        boolean owner = parkings.ownerOf(parkingId).equals(userId);
        RentalRevenue.Result revenue = owner ? rentalRevenue.of(parkingId, start, end) : null;
        Map<UUID, Long> revenueOfVehicle = new HashMap<>();
        if (revenue != null) {
            revenue.perReservation().forEach((reservationId, amount) -> {
                Reservation reservation = revenue.reservations().get(reservationId);
                if (reservation != null) {
                    revenueOfVehicle.merge(reservation.getVehicleId(), amount, Long::sum);
                }
            });
        }

        Map<UUID, int[]> counts = new HashMap<>();
        reservations
                .findByParkingIdAndStatusInAndStartAtGreaterThanEqualAndStartAtLessThan(
                        parkingId, EnumSet.copyOf(union()), start, end)
                .forEach(reservation -> {
                    int[] line = counts.computeIfAbsent(reservation.getVehicleId(), id -> new int[2]);
                    line[CANCELLED.contains(reservation.getStatus()) ? 1 : 0]++;
                });
        int rentals = counts.values().stream().mapToInt(line -> line[0]).sum();
        int cancellations = counts.values().stream().mapToInt(line -> line[1]).sum();

        List<VehicleLine> lines = new ArrayList<>();
        for (var view : vehicleService.list(userId, parkingId)) {
            UUID id = view.vehicle().getId();
            int[] line = counts.getOrDefault(id, new int[2]);
            lines.add(new VehicleLine(
                    id,
                    (view.brandName() + " " + view.modelName()).trim(),
                    view.vehicle().getPlateNumber(),
                    line[0],
                    line[1],
                    owner ? revenueOfVehicle.getOrDefault(id, 0L) : null));
        }
        lines.sort(Comparator.comparingInt(VehicleLine::rentals).reversed().thenComparing(VehicleLine::label));
        List<PerListing> listings = viewCounter.perListing(parkingId, first, last);
        return new Stats(
                first,
                last,
                rentals,
                cancellations,
                rentals + cancellations == 0 ? 0 : cancellations * 100 / (rentals + cancellations),
                reviews.summary(parkingId),
                owner ? revenue.collected() : null,
                owner ? revenue.afterCommission() : null,
                lines.stream().limit(settings.getInt("stats.top_vehicles")).toList(),
                listings.stream().mapToLong(PerListing::views).sum(),
                listings,
                viewCounter.perDay(parkingId, first, last));
    }

    private static Set<ReservationStatus> union() {
        Set<ReservationStatus> all = EnumSet.copyOf(RENTED);
        all.addAll(CANCELLED);
        return all;
    }
}
