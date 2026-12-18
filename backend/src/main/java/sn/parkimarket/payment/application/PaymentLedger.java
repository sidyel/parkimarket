package sn.parkimarket.payment.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Paiements et remboursements en lecture, pour les reçus, l'historique et le relevé (F-CLI-24, F-CLI-50, F-PRO-61).
 * L'appelant contrôle qui a le droit de les voir.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentLedger {

    /**
     * @param amount montant attendu ou payé ; pour un encaissement direct, le montant réellement reçu
     * @param date date du paiement ou de l'encaissement, sinon date de création
     */
    public record Entry(
            String reference,
            UUID transactionId,
            String purpose,
            String mode,
            String channel,
            String status,
            long amount,
            long refunded,
            boolean receiptRejected,
            Instant date,
            String type) {

        /** L'argent a réellement changé de mains. */
        public boolean settledMoney() {
            return switch (status) {
                case "SUCCES", "PARTIELLEMENT_REMBOURSE", "REMBOURSE" -> true;
                case "ENCAISSE" -> !receiptRejected;
                default -> false;
            };
        }
    }

    public record RefundEntry(UUID transactionId, long amount, String status, Instant date) {}

    private static final String SELECT = """
            SELECT p.reference, p.transaction_id, p.purpose, p.mode, p.channel, p.status,
                   coalesce(p.received_amount, p.amount) AS amount,
                   coalesce((SELECT sum(r.amount) FROM refunds r WHERE r.payment_id = p.id AND r.status = 'REUSSI'), 0)
                       AS refunded,
                   p.receipt_rejected_at IS NOT NULL AS receipt_rejected,
                   coalesce(p.received_at, p.confirmed_at, p.created_at) AS date,
                   p.transaction_type AS type
            FROM payments p
            WHERE p.transaction_type IN (:types) AND\s""";

    private static final String ORDER = " ORDER BY coalesce(p.received_at, p.confirmed_at, p.created_at), p.reference";

    private final JdbcClient jdbc;

    private static final List<String> RENTALS = List.of("LOCATION");
    private static final List<String> RENTALS_AND_SALES = List.of("LOCATION", "VENTE");

    /** Les paiements d'une transaction, location ou vente : l'identifiant suffit à la distinguer. */
    public List<Entry> ofTransaction(UUID transactionId) {
        return query("p.transaction_id = :id", transactionId, RENTALS_AND_SALES);
    }

    /** F-CLI-50 : ce que le client a payé, locations et achats. */
    public List<Entry> ofPayer(UUID payerId) {
        return query("p.payer_id = :id", payerId, RENTALS_AND_SALES);
    }

    /** F-PRO-61 : le relevé reste celui des locations. */
    public List<Entry> ofParking(UUID parkingId) {
        return query("p.parking_id = :id", parkingId, RENTALS);
    }

    public List<RefundEntry> refundsOfPayer(UUID payerId) {
        return jdbc.sql("""
                        SELECT p.transaction_id, r.amount, r.status, r.created_at AS date
                        FROM refunds r JOIN payments p ON p.id = r.payment_id
                        WHERE p.payer_id = :id AND p.transaction_type IN ('LOCATION', 'VENTE')
                        ORDER BY r.created_at DESC
                        """).param("id", payerId).query(RefundEntry.class).list();
    }

    private List<Entry> query(String condition, UUID id, List<String> types) {
        return jdbc.sql(SELECT + condition + ORDER)
                .param("id", id)
                .param("types", types)
                .query(Entry.class)
                .list();
    }
}
