package sn.parkimarket.sale.application;

import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.review.application.ReviewableTransactions;
import sn.parkimarket.sale.domain.PurchaseStatus;
import sn.parkimarket.sale.infrastructure.PurchaseHoldRepository;

/** F-CLI-51, RG-40 : une vente conclue peut recevoir un avis de son client. */
@Component
@RequiredArgsConstructor
public class SaleReviewable implements ReviewableTransactions {

    private final PurchaseHoldRepository holds;

    @Override
    public String type() {
        return "VENTE";
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Reviewable> finished(UUID authorId, UUID transactionId) {
        return holds.findById(transactionId)
                .filter(hold -> hold.getClientId().equals(authorId)
                        && hold.getStatus() == PurchaseStatus.CONCLUE
                        && hold.getConcludedAt() != null)
                .map(hold -> new Reviewable(hold.getParkingId(), hold.getListingId(), hold.getConcludedAt()));
    }
}
