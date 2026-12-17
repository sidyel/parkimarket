package sn.parkimarket.payment.infrastructure;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.payment.domain.PaymentMode;
import sn.parkimarket.payment.domain.PaymentPurpose;
import sn.parkimarket.payment.domain.PaymentStatus;
import sn.parkimarket.payment.domain.TransactionType;

/** Lecture des paiements pour l'administrateur (F-ADM-30, F-ADM-01) : filtres facultatifs, du plus récent au plus ancien. */
@Repository
@RequiredArgsConstructor
public class TransactionQueries {

    /**
     * @param from inclus
     * @param to exclu
     */
    public record Criteria(
            UUID parkingId, Instant from, Instant to, TransactionType type, PaymentMode mode, PaymentStatus status) {}

    public record Row(
            UUID id,
            String reference,
            Instant createdAt,
            TransactionType type,
            PaymentPurpose purpose,
            PaymentMode mode,
            PaymentChannel channel,
            PaymentStatus status,
            long amount,
            Long receivedAmount,
            long refundedAmount,
            UUID parkingId,
            UUID payerId) {}

    public record Volumes(long online, long cash) {}

    private static final String SELECT = """
            SELECT p.id, p.reference, p.created_at, p.transaction_type AS type, p.purpose, p.mode, p.channel, p.status,
                   p.amount, p.received_amount,
                   coalesce((SELECT sum(r.amount) FROM refunds r WHERE r.payment_id = p.id AND r.status = 'REUSSI'), 0)
                       AS refunded_amount,
                   p.parking_id, p.payer_id
            FROM payments p
            """;

    private static final String ORDER = " ORDER BY p.created_at DESC, p.id";

    private final JdbcClient jdbc;

    public long count(Criteria criteria) {
        Map<String, Object> params = new HashMap<>();
        return jdbc.sql("SELECT count(*) FROM payments p" + where(criteria, params))
                .params(params)
                .query(Long.class)
                .single();
    }

    public List<Row> page(Criteria criteria, int limit, long offset) {
        Map<String, Object> params = new HashMap<>();
        String sql = SELECT + where(criteria, params) + ORDER + " LIMIT :limit OFFSET :offset";
        params.put("limit", limit);
        params.put("offset", offset);
        return jdbc.sql(sql).params(params).query(Row.class).list();
    }

    public List<Row> all(Criteria criteria) {
        Map<String, Object> params = new HashMap<>();
        return jdbc.sql(SELECT + where(criteria, params) + ORDER)
                .params(params)
                .query(Row.class)
                .list();
    }

    /** Argent réellement encaissé sur la période : en ligne net des remboursements, en direct hors encaissements rejetés. */
    public Volumes volumes(Instant from, Instant to) {
        return jdbc.sql("""
                        SELECT
                          coalesce((SELECT sum(p.amount - coalesce((SELECT sum(r.amount) FROM refunds r
                                      WHERE r.payment_id = p.id AND r.status = 'REUSSI'), 0))
                                    FROM payments p
                                    WHERE p.mode = 'EN_LIGNE'
                                      AND p.status IN ('SUCCES', 'PARTIELLEMENT_REMBOURSE', 'REMBOURSE')
                                      AND p.confirmed_at >= :from AND p.confirmed_at < :to), 0) AS online,
                          coalesce((SELECT sum(p.received_amount)
                                    FROM payments p
                                    WHERE p.status = 'ENCAISSE' AND p.receipt_rejected_at IS NULL
                                      AND p.received_at >= :from AND p.received_at < :to), 0) AS cash
                        """)
                .param("from", utc(from))
                .param("to", utc(to))
                .query(Volumes.class)
                .single();
    }

    /** Paiement en ligne d'une transaction, encaissé sur la période. */
    public record OnlineCollection(UUID transactionId, long paid, long refunded) {}

    public List<OnlineCollection> onlineCollections(UUID parkingId, Instant from, Instant to) {
        return jdbc.sql("""
                        SELECT p.transaction_id, p.amount AS paid,
                               coalesce((SELECT sum(r.amount) FROM refunds r
                                         WHERE r.payment_id = p.id AND r.status = 'REUSSI'), 0) AS refunded
                        FROM payments p
                        WHERE p.parking_id = :parking AND p.mode = 'EN_LIGNE' AND p.transaction_type = 'LOCATION'
                          AND p.status IN ('SUCCES', 'PARTIELLEMENT_REMBOURSE', 'REMBOURSE')
                          AND p.confirmed_at >= :from AND p.confirmed_at < :to
                        """)
                .param("parking", parkingId)
                .param("from", utc(from))
                .param("to", utc(to))
                .query(OnlineCollection.class)
                .list();
    }

    public record CashCollection(UUID transactionId, long received) {}

    public List<CashCollection> cashCollections(UUID parkingId, Instant from, Instant to) {
        return jdbc.sql("""
                        SELECT p.transaction_id, sum(p.received_amount) AS received
                        FROM payments p
                        WHERE p.parking_id = :parking AND p.status = 'ENCAISSE' AND p.transaction_type = 'LOCATION'
                          AND p.receipt_rejected_at IS NULL
                          AND p.received_at >= :from AND p.received_at < :to
                        GROUP BY p.transaction_id
                        """)
                .param("parking", parkingId)
                .param("from", utc(from))
                .param("to", utc(to))
                .query(CashCollection.class)
                .list();
    }

    private static String where(Criteria criteria, Map<String, Object> params) {
        StringBuilder where = new StringBuilder(" WHERE true");
        if (criteria.parkingId() != null) {
            where.append(" AND p.parking_id = :parking");
            params.put("parking", criteria.parkingId());
        }
        if (criteria.from() != null) {
            where.append(" AND p.created_at >= :from");
            params.put("from", utc(criteria.from()));
        }
        if (criteria.to() != null) {
            where.append(" AND p.created_at < :to");
            params.put("to", utc(criteria.to()));
        }
        if (criteria.type() != null) {
            where.append(" AND p.transaction_type = :type");
            params.put("type", criteria.type().name());
        }
        if (criteria.mode() != null) {
            where.append(" AND p.mode = :mode");
            params.put("mode", criteria.mode().name());
        }
        if (criteria.status() != null) {
            where.append(" AND p.status = :status");
            params.put("status", criteria.status().name());
        }
        return where.toString();
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
