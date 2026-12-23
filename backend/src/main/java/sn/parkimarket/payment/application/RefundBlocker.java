package sn.parkimarket.payment.application;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.payment.infrastructure.RefundRepository;
import sn.parkimarket.user.application.AccountBlocker;

/** F-CLI-06 : tant que la plateforme doit un remboursement à la personne, son compte reste ouvert. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class RefundBlocker implements AccountBlocker {

    private final RefundRepository refunds;

    @Override
    public List<String> reasons(UUID userId) {
        return refunds.unpaidFor(userId) ? List.of("MONEY_OWED_TO_YOU") : List.of();
    }
}
