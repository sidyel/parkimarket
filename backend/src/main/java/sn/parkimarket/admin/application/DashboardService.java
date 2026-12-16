package sn.parkimarket.admin.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.finance.application.BalanceService;
import sn.parkimarket.listing.application.ListingService;
import sn.parkimarket.parking.application.EstablishmentService;
import sn.parkimarket.payment.application.AdminTransactionService;
import sn.parkimarket.rental.application.OwnerReservationService;
import sn.parkimarket.user.application.UserService;

/** Indicateurs clés d'un mois (F-ADM-01). Chaque chiffre est calculé par le module qui possède les données. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DashboardService {

    /**
     * Les montants et les compteurs de réservations et de clients portent sur le mois ; les commissions espèces non
     * réglées, les établissements actifs et les annonces en ligne sont l'état du moment.
     */
    public record Indicators(
            YearMonth month,
            long onlineVolume,
            long cashVolume,
            long commissionsEarned,
            long cashCommissionsUnsettled,
            long activeParkings,
            long publishedListings,
            long reservations,
            long newClients) {}

    private final AdminTransactionService transactions;
    private final BalanceService balances;
    private final EstablishmentService establishments;
    private final ListingService listings;
    private final OwnerReservationService reservations;
    private final UserService users;
    private final Clock clock;

    /** @param month {@code null} pour le mois en cours, à Dakar */
    public Indicators of(YearMonth month) {
        YearMonth asked =
                month != null ? month : YearMonth.from(LocalDate.ofInstant(clock.instant(), BusinessTime.ZONE));
        Instant from = BusinessTime.toInstant(asked.atDay(1).atStartOfDay());
        Instant to = BusinessTime.toInstant(asked.plusMonths(1).atDay(1).atStartOfDay());
        var volumes = transactions.volumes(from, to);
        return new Indicators(
                asked,
                volumes.online(),
                volumes.cash(),
                balances.commissionsEarned(from, to),
                balances.unsettledCashCommissions(),
                establishments.countActive(),
                listings.countPublished(),
                reservations.countKept(from, to),
                users.countNewClients(from, to));
    }
}
