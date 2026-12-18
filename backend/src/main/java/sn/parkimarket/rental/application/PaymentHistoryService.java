package sn.parkimarket.rental.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.payment.application.PaymentLedger;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/** F-CLI-50 : ce que le client a payé, ce qui lui a été remboursé, et ses cautions. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentHistoryService {

    public record Line(
            UUID reservationId,
            String reservationReference,
            long amount,
            String status,
            String channel,
            Instant date,
            String kind) {}

    public record History(List<Line> payments, List<Line> refunds, List<Line> deposits) {}

    private final ReservationRepository reservations;
    private final PaymentLedger ledger;
    private final sn.parkimarket.sale.application.PurchaseService purchases;

    public History of(UUID clientId) {
        List<PaymentLedger.Entry> paid = ledger.ofPayer(clientId).stream()
                .filter(PaymentLedger.Entry::settledMoney)
                .sorted(java.util.Comparator.comparing(PaymentLedger.Entry::date)
                        .reversed())
                .toList();
        List<PaymentLedger.RefundEntry> refunded = ledger.refundsOfPayer(clientId);
        Map<UUID, Reservation> byId = reservations
                .findAllById(Stream.concat(
                                paid.stream().map(PaymentLedger.Entry::transactionId),
                                refunded.stream().map(PaymentLedger.RefundEntry::transactionId))
                        .distinct()
                        .toList())
                .stream()
                .collect(Collectors.toMap(Reservation::getId, Function.identity()));
        // F-CLI-35 : les achats payés en ligne apparaissent avec les locations.
        Map<UUID, String> sales = purchases.references(Stream.concat(
                        paid.stream().map(PaymentLedger.Entry::transactionId),
                        refunded.stream().map(PaymentLedger.RefundEntry::transactionId))
                .filter(id -> !byId.containsKey(id))
                .distinct()
                .toList());
        return new History(
                paid.stream()
                        .filter(entry ->
                                byId.containsKey(entry.transactionId()) || sales.containsKey(entry.transactionId()))
                        .map(entry -> new Line(
                                entry.transactionId(),
                                label(byId, sales, entry.transactionId()),
                                entry.amount(),
                                entry.status(),
                                entry.channel(),
                                entry.date(),
                                byId.containsKey(entry.transactionId()) ? "LOCATION" : "VENTE"))
                        .toList(),
                refunded.stream()
                        .filter(entry ->
                                byId.containsKey(entry.transactionId()) || sales.containsKey(entry.transactionId()))
                        .map(entry -> new Line(
                                entry.transactionId(),
                                label(byId, sales, entry.transactionId()),
                                entry.amount(),
                                entry.status(),
                                null,
                                entry.date(),
                                byId.containsKey(entry.transactionId()) ? "LOCATION" : "VENTE"))
                        .toList(),
                reservations.findTop50ByClientIdOrderByCreatedAtDesc(clientId).stream()
                        .filter(reservation -> reservation.getDepositAmount() > 0)
                        .map(reservation -> new Line(
                                reservation.getId(),
                                reservation.getReference(),
                                reservation.getDepositAmount(),
                                reservation.getDepositStatus().name(),
                                null,
                                null,
                                "LOCATION"))
                        .toList());
    }

    private static String label(Map<UUID, Reservation> rentals, Map<UUID, String> sales, UUID id) {
        return rentals.containsKey(id) ? rentals.get(id).getReference() : sales.get(id);
    }
}
