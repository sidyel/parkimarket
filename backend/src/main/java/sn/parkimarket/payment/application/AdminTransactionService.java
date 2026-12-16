package sn.parkimarket.payment.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.parking.application.ParkingLookup;
import sn.parkimarket.payment.domain.PaymentMode;
import sn.parkimarket.payment.domain.PaymentStatus;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.payment.infrastructure.TransactionQueries;
import sn.parkimarket.payment.infrastructure.TransactionQueries.Criteria;
import sn.parkimarket.payment.infrastructure.TransactionQueries.Row;
import sn.parkimarket.payment.infrastructure.TransactionQueries.Volumes;
import sn.parkimarket.user.application.UserService;

/** Toutes les transactions, pour l'administrateur (F-ADM-30), et le volume d'affaires (F-ADM-01). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminTransactionService {

    public static final int MAX_SIZE = 100;

    /**
     * @param from premier jour inclus, à Dakar
     * @param to dernier jour inclus, à Dakar
     */
    public record Filter(
            UUID parkingId,
            LocalDate from,
            LocalDate to,
            TransactionType type,
            PaymentMode mode,
            PaymentStatus status) {}

    public record Item(Row payment, String parkingName, String clientName) {}

    public record Page(List<Item> items, long total, int page, int pageSize) {}

    private final TransactionQueries transactions;
    private final ParkingLookup parkings;
    private final UserService users;
    private final AuditService audit;

    /** @param page première page : 1 */
    public Page search(Filter filter, int page, int size) {
        if (page < 1 || size < 1 || size > MAX_SIZE) {
            throw invalid("Page ou taille invalide (1 à " + MAX_SIZE + ").");
        }
        Criteria criteria = criteria(filter);
        return new Page(
                named(transactions.page(criteria, size, (long) (page - 1) * size)),
                transactions.count(criteria),
                page,
                size);
    }

    /** Toutes les lignes du filtre, pour l'export. L'export contient des noms de clients : il est journalisé. */
    @Transactional
    public List<Item> export(Filter filter, String ip) {
        List<Item> items = named(transactions.all(criteria(filter)));
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("rows", items.size());
        put(details, "parkingId", filter.parkingId());
        put(details, "from", filter.from());
        put(details, "to", filter.to());
        put(details, "type", filter.type());
        put(details, "mode", filter.mode());
        put(details, "status", filter.status());
        audit.record("TRANSACTIONS_EXPORTED", "PAYMENT", null, null, details, ip);
        return items;
    }

    public Volumes volumes(Instant from, Instant to) {
        return transactions.volumes(from, to);
    }

    private List<Item> named(List<Row> rows) {
        Map<UUID, String> parkingNames = parkings.namesOf(rows.stream()
                .map(Row::parkingId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        Map<UUID, String> clients =
                users.displayNames(rows.stream().map(Row::payerId).distinct().toList());
        return rows.stream()
                .map(row -> new Item(
                        row,
                        row.parkingId() == null ? null : parkingNames.get(row.parkingId()),
                        clients.get(row.payerId())))
                .toList();
    }

    private static Criteria criteria(Filter filter) {
        if (filter.from() != null && filter.to() != null && filter.to().isBefore(filter.from())) {
            throw invalid("La fin de la période précède son début.");
        }
        return new Criteria(
                filter.parkingId(),
                filter.from() == null
                        ? null
                        : BusinessTime.toInstant(filter.from().atStartOfDay()),
                filter.to() == null
                        ? null
                        : BusinessTime.toInstant(filter.to().plusDays(1).atStartOfDay()),
                filter.type(),
                filter.mode(),
                filter.status());
    }

    private static void put(Map<String, Object> details, String key, Object value) {
        if (value != null) {
            details.put(key, value.toString());
        }
    }

    private static ApiException invalid(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, detail);
    }
}
