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
            Instant date) {}

    public record History(List<Line> payments, List<Line> refunds, List<Line> deposits) {}

    private final ReservationRepository reservations;
    private final PaymentLedger ledger;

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
        return new History(
                paid.stream()
                        .filter(entry -> byId.containsKey(entry.transactionId()))
                        .map(entry -> new Line(
                                entry.transactionId(),
                                byId.get(entry.transactionId()).getReference(),
                                entry.amount(),
                                entry.status(),
                                entry.channel(),
                                entry.date()))
                        .toList(),
                refunded.stream()
                        .filter(entry -> byId.containsKey(entry.transactionId()))
                        .map(entry -> new Line(
                                entry.transactionId(),
                                byId.get(entry.transactionId()).getReference(),
                                entry.amount(),
                                entry.status(),
                                null,
                                entry.date()))
                        .toList(),
                reservations.findTop50ByClientIdOrderByCreatedAtDesc(clientId).stream()
                        .filter(reservation -> reservation.getDepositAmount() > 0)
                        .map(reservation -> new Line(
                                reservation.getId(),
                                reservation.getReference(),
                                reservation.getDepositAmount(),
                                reservation.getDepositStatus().name(),
                                null,
                                null))
                        .toList());
    }
}
