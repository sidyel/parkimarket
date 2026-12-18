package sn.parkimarket.sale.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Heures limites des offres (F-CLI-32). */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class SaleJobs {

    private final OfferService offers;
    private final PurchaseService purchases;

    @Scheduled(fixedDelayString = "${app.jobs.offer-expiry-delay:PT10M}", initialDelayString = "PT4M")
    @SchedulerLock(name = "sale-offer-expiry", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    void expireOffers() {
        offers.expireDue();
    }

    @Scheduled(fixedDelayString = "${app.jobs.purchase-delay:PT5M}", initialDelayString = "PT3M")
    @SchedulerLock(name = "sale-purchases", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    void purchases() {
        purchases.expirePayments();
        purchases.expireDue();
        purchases.remind();
        purchases.settleDesists();
        purchases.autoConfirm();
        purchases.releaseDue();
    }
}
