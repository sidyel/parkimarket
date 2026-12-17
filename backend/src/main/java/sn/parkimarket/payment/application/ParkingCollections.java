package sn.parkimarket.payment.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.payment.infrastructure.TransactionQueries;

/** Ce qu'un établissement a encaissé sur une période (F-PRO-60). L'appelant contrôle qui a le droit de le voir. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParkingCollections {

    public record Online(UUID transactionId, long paid, long refunded) {}

    private final TransactionQueries transactions;

    public List<Online> online(UUID parkingId, Instant from, Instant to) {
        return transactions.onlineCollections(parkingId, from, to).stream()
                .map(row -> new Online(row.transactionId(), row.paid(), row.refunded()))
                .toList();
    }

    public long cash(UUID parkingId, Instant from, Instant to) {
        return transactions.cashCollected(parkingId, from, to);
    }
}
