package sn.parkimarket.sale.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.admin.application.FeatureService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.admin.domain.Feature;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.finance.application.CommissionRateService;
import sn.parkimarket.finance.application.CommissionService;
import sn.parkimarket.finance.domain.CommissionType;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.listing.application.SaleListingEffects;
import sn.parkimarket.messaging.application.ContactUnlockSource;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.parking.application.ParkingLookup;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.application.PaymentTransactions.PaidOutcome;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.payment.domain.PaymentPurpose;
import sn.parkimarket.payment.domain.RefundReason;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.application.SaleRentalEffects;
import sn.parkimarket.sale.domain.PurchaseHold;
import sn.parkimarket.sale.domain.PurchaseStatus;
import sn.parkimarket.sale.domain.SaleException;
import sn.parkimarket.sale.infrastructure.PurchaseHoldRepository;

/**
 * Le parcours d'un achat : blocage (F-CLI-33, F-PRO-41, RG-30), désistement (RG-31), conclusion (F-PRO-42, RG-32,
 * RG-33), remise et fonds (F-CLI-35, 8.7).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class PurchaseService implements ContactUnlockSource {

    public static final String ALREADY_HELD = "VEHICLE_ALREADY_HELD";
    public static final String TERMS_REQUIRED = "PURCHASE_TERMS_REQUIRED";
    public static final String UPCOMING_RENTALS = "SALE_UPCOMING_RENTALS";
    public static final String RENTAL_IN_PROGRESS = "SALE_RENTAL_IN_PROGRESS";
    public static final String BALANCE_PENDING = "SALE_BALANCE_PENDING";
    public static final String MODE_UNAVAILABLE = "SALE_MODE_UNAVAILABLE";
    private static final int BATCH = 100;
    private static final String TYPE = "SALE";

    private final PurchaseHoldRepository holds;
    private final OfferService offers;
    private final PublicListingService listings;
    private final ParkingAccess parkings;
    private final ParkingLookup parkingNames;
    private final CommissionRateService rates;
    private final CommissionService commissions;
    private final PaymentService payments;
    private final SaleFunds funds;
    private final SaleListingEffects listingEffects;
    private final SaleRentalEffects rentalEffects;
    private final SaleNotices notices;
    private final AdminAlertService alerts;
    private final FeatureService features;
    private final SettingService settings;
    private final Clock clock;

    /** Le client voit les coordonnées de l'établissement dès que le véhicule est bloqué pour lui (F-CLI-52, option C). */
    @Override
    @Transactional(readOnly = true)
    public boolean unlocked(UUID clientId, UUID parkingId) {
        return holds.existsByClientIdAndParkingIdAndStatusIn(
                clientId, parkingId, List.of(PurchaseStatus.BLOQUEE, PurchaseStatus.CONCLUE));
    }

    // ----- blocage -----

    /** F-CLI-33 : bloque le véhicule. Avec un acompte payable en ligne, le blocage commence au paiement. */
    public PurchaseHold block(UUID clientId, UUID listingId, boolean termsAccepted) {
        var sale = listings.saleOf(listingId);
        if (parkings.staffOf(sale.parkingId()).contains(clientId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "SALE_OWN_ESTABLISHMENT", "Vous ne pouvez pas acheter chez vous.");
        }
        var offer = offers.agreedPrice(clientId, listingId);
        long price = offer.map(o -> o.getAgreedAmount()).orElse(sale.price());
        long deposit = Math.min(sale.depositAmount() == null ? 0 : sale.depositAmount(), price);
        if (deposit > 0 && !termsAccepted) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, TERMS_REQUIRED, "Acceptez les conditions du blocage pour continuer.");
        }
        var applied = rates.resolve(CommissionType.VENTE, sale.parkingId());
        Instant now = clock.instant();
        PurchaseHold hold = new PurchaseHold(
                clientId,
                listingId,
                sale.parkingId(),
                sale.vehicleId(),
                sale.price(),
                price,
                offer.map(o -> o.getId()).orElse(null),
                deposit,
                new PurchaseHold.Terms(applied.id(), applied.rateBp(), applied.cap()),
                termsAccepted ? now : null);
        boolean online = deposit > 0 && features.isEnabled(Feature.PAYMENT_SECURE);
        try {
            if (online) {
                hold.awaitDeposit(now.plus(Duration.ofMinutes(settings.getInt("payment.expiry_minutes"))));
            } else {
                hold.blockWithoutDeposit(now, until(sale.parkingId(), now));
            }
            holds.saveAndFlush(hold);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT, ALREADY_HELD, "Ce véhicule est déjà bloqué pour un autre client.");
        } catch (SaleException ex) {
            throw SaleErrors.conflict(ex);
        }
        if (!online) {
            blocked(hold);
        }
        return hold;
    }

    /** Le paiement en ligne d'un achat est arrivé (acompte ou solde). */
    PaidOutcome paid(UUID id) {
        PurchaseHold hold = holds.lockById(id).orElseThrow();
        Instant now = clock.instant();
        if (hold.getStatus() == PurchaseStatus.ACOMPTE_EN_ATTENTE) {
            hold.deposited(now, until(hold.getParkingId(), now));
            holds.flush();
            blocked(hold);
            return PaidOutcome.PAID;
        }
        if (hold.getStatus() == PurchaseStatus.CONCLUE && !hold.balanceSettled()) {
            hold.balancePaid(now);
            return PaidOutcome.PAID;
        }
        if (hold.wasNeverBlocked() && stillFree(hold)) {
            // Acompte payé après le délai : le blocage est rétabli si personne d'autre n'a bloqué le véhicule.
            hold.reinstate(now, until(hold.getParkingId(), now));
            holds.flush();
            blocked(hold);
            return PaidOutcome.REINSTATED;
        }
        return PaidOutcome.REFUND_REQUIRED;
    }

    private boolean stillFree(PurchaseHold hold) {
        if (holds.existsByVehicleIdAndStatusIn(
                hold.getVehicleId(), List.of(PurchaseStatus.ACOMPTE_EN_ATTENTE, PurchaseStatus.BLOQUEE))) {
            return false;
        }
        try {
            listings.saleOf(hold.getListingId());
            return true;
        } catch (ApiException ex) {
            return false;
        }
    }

    private void blocked(PurchaseHold hold) {
        listingEffects.suspendRental(hold.getVehicleId());
        String title = listings.titles(List.of(hold.getListingId())).get(hold.getListingId());
        String client = notices.name(hold.getClientId());
        Instant until = hold.getExpiresAt();
        notices.toClient(
                hold.getClientId(),
                TYPE + "_HOLD",
                "sale.hold.mine",
                SaleNotices.CLIENT_PURCHASES,
                title,
                SaleNotices.date(until));
        notices.toStaff(
                hold.getParkingId(), TYPE + "_HOLD", "sale.hold.blocked", client, title, SaleNotices.date(until));
    }

    /** RG-30 : durée de l'établissement, sinon celle de la plateforme, jamais au-delà du maximum. */
    private Instant until(UUID parkingId, Instant now) {
        int hours = parkings.purchaseHoldHours(parkingId).orElseGet(() -> settings.getInt("sales.hold_hours"));
        return now.plus(Duration.ofHours(Math.min(hours, settings.getInt("sales.hold_max_hours"))));
    }

    // ----- désistement et fin du blocage -----

    /** Le client renonce : l'acompte payé en ligne reste à l'établissement (RG-31, conditions acceptées). */
    public PurchaseHold desistByClient(UUID clientId, UUID id) {
        PurchaseHold hold = mine(clientId, id);
        boolean waiting = hold.getStatus() == PurchaseStatus.ACOMPTE_EN_ATTENTE;
        try {
            hold.cancel("CLIENT", "Désistement du client", clock.instant());
            if (waiting) {
                payments.cancelPending(TransactionType.VENTE, hold.getId());
            } else {
                hold.keepDeposit();
            }
        } catch (SaleException ex) {
            throw SaleErrors.conflict(ex);
        }
        if (!waiting) {
            ended(hold, "sale.hold.cancelled");
            funds.release(hold);
        }
        return hold;
    }

    /** RG-31 : l'établissement déclare le désistement ; le client peut contester pendant un délai. */
    public PurchaseHold desistByParking(UUID userId, UUID parkingId, UUID id, String reason) {
        parkings.require(userId, parkingId, true);
        PurchaseHold hold = ofParking(parkingId, id);
        Instant now = clock.instant();
        try {
            hold.cancel("PARKING", reason, now);
            if (funds.shares(hold).kept() > 0) {
                hold.awaitContest(now.plus(Duration.ofHours(settings.getInt("sales.desist_contest_hours"))));
            } else {
                hold.refundDeposit();
            }
        } catch (SaleException ex) {
            throw SaleErrors.conflict(ex);
        }
        listingEffects.resumeRental(hold.getVehicleId());
        String title = titleOf(hold);
        notices.toClient(
                hold.getClientId(),
                TYPE + "_DESIST",
                "sale.hold.desist",
                SaleNotices.CLIENT_PURCHASES,
                title,
                SaleNotices.date(hold.getContestUntil() == null ? now : hold.getContestUntil()));
        return hold;
    }

    /** RG-31 : le client conteste le désistement déclaré par l'établissement ; l'acompte reste bloqué, alerte. */
    public PurchaseHold contestDesist(UUID clientId, UUID id) {
        PurchaseHold hold = mine(clientId, id);
        try {
            hold.contestDesist(clock.instant());
        } catch (SaleException ex) {
            throw SaleErrors.conflict(ex);
        }
        alerts.open(
                "PURCHASE_DESIST_CONTESTED",
                "PURCHASE",
                hold.getId(),
                hold.getParkingId(),
                "Le client conteste le désistement déclaré par l'établissement : l'acompte reste bloqué");
        return hold;
    }

    /** Fin du blocage sans conclusion : le véhicule est libéré et l'acompte rendu (RG-31). */
    public int expireDue() {
        int done = 0;
        for (PurchaseHold due : holds.expired(clock.instant(), PageRequest.of(0, BATCH))) {
            PurchaseHold hold = holds.lockById(due.getId()).orElseThrow();
            if (hold.getStatus() != PurchaseStatus.BLOQUEE) {
                continue;
            }
            hold.expire();
            hold.refundDeposit();
            payments.closeTransaction(TransactionType.VENTE, hold.getId(), RefundReason.PURCHASE_NOT_CONCLUDED);
            ended(hold, "sale.hold.expired");
            done++;
        }
        return done;
    }

    /** L'acompte n'a pas été payé à temps : le blocage n'a jamais commencé. */
    public int expirePayments() {
        int done = 0;
        for (PurchaseHold due : holds.paymentExpired(clock.instant(), PageRequest.of(0, BATCH))) {
            PurchaseHold hold = holds.lockById(due.getId()).orElseThrow();
            if (hold.getStatus() == PurchaseStatus.ACOMPTE_EN_ATTENTE) {
                hold.expire();
                payments.cancelPending(TransactionType.VENTE, hold.getId());
                done++;
            }
        }
        return done;
    }

    /** 13.2 : rappel avant la fin du blocage. */
    public int remind() {
        Instant now = clock.instant();
        Instant before = now.plus(Duration.ofHours(settings.getInt("sales.hold_reminder_hours")));
        int done = 0;
        for (PurchaseHold hold : holds.remindable(now, before, PageRequest.of(0, BATCH))) {
            hold.reminded(now);
            String title = titleOf(hold);
            notices.toClient(
                    hold.getClientId(),
                    TYPE + "_HOLD_REMINDER",
                    "sale.hold.reminder",
                    SaleNotices.CLIENT_PURCHASES,
                    title,
                    SaleNotices.date(hold.getExpiresAt()));
            notices.toStaff(
                    hold.getParkingId(),
                    TYPE + "_HOLD_REMINDER",
                    "sale.hold.reminder_staff",
                    title,
                    SaleNotices.date(hold.getExpiresAt()));
            done++;
        }
        return done;
    }

    /** Le délai de contestation est passé sans réponse : l'acompte est conservé (RG-31). */
    public int settleDesists() {
        int done = 0;
        for (PurchaseHold due : holds.contestElapsed(clock.instant(), PageRequest.of(0, BATCH))) {
            PurchaseHold hold = holds.lockById(due.getId()).orElseThrow();
            if ("EN_ATTENTE".equals(hold.getDepositOutcome())) {
                hold.keepDeposit();
                funds.release(hold);
                done++;
            }
        }
        return done;
    }

    private void ended(PurchaseHold hold, String key) {
        listingEffects.resumeRental(hold.getVehicleId());
        String title = titleOf(hold);
        notices.toClient(hold.getClientId(), TYPE + "_HOLD_END", key, SaleNotices.CLIENT_PURCHASES, title);
        notices.toStaff(hold.getParkingId(), TYPE + "_HOLD_END", key, title);
    }

    // ----- conclusion -----

    /** Ce que la conclusion annulera (RG-32), pour avertir l'établissement avant. */
    @Transactional(readOnly = true)
    public List<SaleRentalEffects.Affected> upcomingRentals(UUID userId, UUID parkingId, UUID id) {
        parkings.require(userId, parkingId, false);
        var hold = holds.findById(id)
                .filter(found -> found.getParkingId().equals(parkingId))
                .orElseThrow(SaleErrors::notFound);
        return rentalEffects.upcoming(hold.getVehicleId());
    }

    /**
     * F-PRO-42 : conclut la vente. Le prix final est celui du blocage sauf si l'établissement en saisit un autre ; la
     * commission est calculée dessus, plafonnée (RG-33), au taux figé.
     *
     * @param online le client règle le solde en ligne (paiement sécurisé), sinon en direct
     * @param cancelRentals l'établissement a lu l'avertissement : les locations futures seront annulées (RG-32)
     */
    public PurchaseHold conclude(
            UUID userId, UUID parkingId, UUID id, Long finalPrice, boolean online, boolean cancelRentals) {
        parkings.require(userId, parkingId, true);
        PurchaseHold hold = ofParking(parkingId, id);
        long price = finalPrice == null ? hold.getPrice() : finalPrice;
        var upcoming = rentalEffects.upcoming(hold.getVehicleId());
        if (!upcoming.isEmpty() && !cancelRentals) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    UPCOMING_RENTALS,
                    upcoming.size() + " location(s) à venir seront annulées : confirmez pour continuer.");
        }
        var money = payments.onlineMoney(TransactionType.VENTE, hold.getId());
        long paidOnline = Math.max(0, money.paid() - money.refunded());
        long balance = Math.max(0, price - paidOnline);
        String mode = balance == 0 ? "AUCUN" : online ? "EN_LIGNE" : "DIRECT";
        if ("EN_LIGNE".equals(mode) && !features.isEnabled(Feature.PAYMENT_SECURE)
                || "DIRECT".equals(mode) && !features.isEnabled(Feature.PAYMENT_DIRECT)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, MODE_UNAVAILABLE, "Ce mode de paiement n'est pas proposé pour le moment.");
        }
        try {
            hold.conclude(price, mode, balance, clock.instant());
        } catch (SaleException ex) {
            throw SaleErrors.conflict(ex);
        }
        var cancelled = rentalEffects.cancelUpcoming(hold.getVehicleId());
        cancelled.forEach(affected -> notices.toClient(
                affected.clientId(),
                TYPE + "_RENTAL_CANCELLED",
                "sale.cancelled_rental",
                "/mes-reservations",
                affected.reference()));
        listingEffects.closeAllAndMarkSold(hold.getVehicleId());
        if ("DIRECT".equals(mode)) {
            payments.requestCash(
                    TransactionType.VENTE, hold.getId(), hold.getClientId(), parkingId, PaymentPurpose.SOLDE, balance);
        }
        long alertBelow = hold.getListedPrice() * (100 - settings.getInt("sales.price_alert_percent")) / 100;
        if (price < alertBelow) {
            alerts.open(
                    "SALE_PRICE_BELOW_LISTING",
                    "PURCHASE",
                    hold.getId(),
                    parkingId,
                    "Prix final de " + price + " FCFA, à plus de "
                            + settings.getInt("sales.price_alert_percent") + " % sous le prix affiché ("
                            + hold.getListedPrice() + " FCFA)");
        }
        notices.toClient(
                hold.getClientId(),
                TYPE + "_CONCLUDED",
                "sale.concluded",
                SaleNotices.CLIENT_PURCHASES,
                titleOf(hold),
                SaleNotices.amount(price));
        return hold;
    }

    /** F-PRO-34 : le solde payé en direct à l'établissement. La commission due est enregistrée. */
    public PurchaseHold cashReceived(UUID userId, UUID parkingId, UUID id) {
        parkings.require(userId, parkingId, true);
        PurchaseHold hold = ofParking(parkingId, id);
        if (hold.getStatus() != PurchaseStatus.CONCLUE
                || !"DIRECT".equals(hold.getBalanceMode())
                || hold.balanceSettled()) {
            throw new ApiException(HttpStatus.CONFLICT, PurchaseHold.BAD_STATE, "Aucun solde direct n'est attendu.");
        }
        Instant now = clock.instant();
        var payment = payments.collectCash(
                TransactionType.VENTE, hold.getId(), hold.getBalanceAmount(), PaymentChannel.ESPECES, userId, now);
        hold.balancePaid(now);
        hold.awaitClientConfirmation(now.plus(Duration.ofHours(settings.getInt("sales.client_confirmation_hours"))));
        commissions.recordDue(
                parkingId,
                parkings.ownerOf(parkingId),
                TransactionType.VENTE.name(),
                hold.getId(),
                payment.getId(),
                hold.getFinalPrice(),
                hold.getCommissionRateBp(),
                funds.dueByOwner(hold));
        notices.toClient(
                hold.getClientId(),
                TYPE + "_CASH",
                "sale.cash",
                SaleNotices.CLIENT_PURCHASES,
                SaleNotices.amount(hold.getBalanceAmount()),
                titleOf(hold));
        return hold;
    }

    /** 8.4, étape 5 : le client dit s'il a bien payé le solde. */
    public void confirmCash(UUID clientId, UUID id, boolean paid) {
        PurchaseHold hold = mine(clientId, id);
        var question = payments.pendingCashQuestion(TransactionType.VENTE, hold.getId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.CONFLICT, PurchaseHold.BAD_STATE, "Aucune question n'attend votre réponse."));
        payments.confirmCash(clientId, question.reference(), paid);
        hold.clientConfirmationClosed();
    }

    /** Le client n'a pas répondu dans le délai : l'encaissement est considéré comme confirmé. */
    public int autoConfirm() {
        int done = 0;
        for (PurchaseHold due : holds.confirmationDue(clock.instant(), PageRequest.of(0, BATCH))) {
            PurchaseHold hold = holds.lockById(due.getId()).orElseThrow();
            payments.autoConfirmCash(TransactionType.VENTE, hold.getId());
            hold.clientConfirmationClosed();
            done++;
        }
        return done;
    }

    // ----- remise et fonds -----

    /** F-PRO-41 : « Véhicule remis ». Impossible tant que le solde n'est pas réglé ou qu'une location est en cours. */
    public PurchaseHold declareHandover(UUID userId, UUID parkingId, UUID id) {
        parkings.require(userId, parkingId, true);
        PurchaseHold hold = ofParking(parkingId, id);
        if (hold.getStatus() == PurchaseStatus.CONCLUE && !hold.balanceSettled()) {
            throw new ApiException(
                    HttpStatus.CONFLICT, BALANCE_PENDING, "Le solde de la vente n'est pas encore réglé.");
        }
        if (rentalEffects.inProgress(hold.getVehicleId())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    RENTAL_IN_PROGRESS,
                    "Une location est en cours sur ce véhicule : remettez-le après son retour.");
        }
        Instant now = clock.instant();
        try {
            hold.declareHandover(now, now.plus(Duration.ofHours(settings.getInt("sales.handover_release_hours"))));
        } catch (SaleException ex) {
            throw SaleErrors.conflict(ex);
        }
        notices.toClient(
                hold.getClientId(), TYPE + "_HANDOVER", "sale.handover", SaleNotices.CLIENT_PURCHASES, titleOf(hold));
        return hold;
    }

    /** F-CLI-35 : « J'ai reçu les clés », les fonds sont libérés. */
    public PurchaseHold confirmKeys(UUID clientId, UUID id) {
        PurchaseHold hold = mine(clientId, id);
        try {
            hold.confirmKeys(clock.instant());
        } catch (SaleException ex) {
            throw SaleErrors.conflict(ex);
        }
        release(hold);
        return hold;
    }

    /** F-CLI-35 : « Je conteste » : les fonds restent bloqués et l'administrateur est alerté. */
    public PurchaseHold dispute(UUID clientId, UUID id, String reason) {
        PurchaseHold hold = mine(clientId, id);
        try {
            hold.dispute(reason, clock.instant());
        } catch (SaleException ex) {
            throw SaleErrors.conflict(ex);
        }
        alerts.open(
                "PURCHASE_DISPUTED",
                "PURCHASE",
                hold.getId(),
                hold.getParkingId(),
                "Le client conteste la remise du véhicule : fonds bloqués. " + (reason == null ? "" : reason));
        notices.toStaff(
                hold.getParkingId(), TYPE + "_DISPUTED", "sale.disputed", notices.name(clientId), titleOf(hold));
        return hold;
    }

    /** Sans contestation 72 h (réglable) après la remise déclarée, les fonds sont libérés. */
    public int releaseDue() {
        int done = 0;
        for (PurchaseHold due : holds.releasable(clock.instant(), PageRequest.of(0, BATCH))) {
            PurchaseHold hold = holds.lockById(due.getId()).orElseThrow();
            if (hold.releasable(clock.instant())) {
                release(hold);
                done++;
            }
        }
        return done;
    }

    private void release(PurchaseHold hold) {
        funds.release(hold);
        notices.toStaff(hold.getParkingId(), TYPE + "_RELEASED", "sale.released", titleOf(hold));
    }

    // ----- décision de l'administrateur -----

    public static final String DISPUTED = "PURCHASE_DISPUTED";
    public static final String DESIST_CONTESTED = "PURCHASE_DESIST_CONTESTED";
    public static final String RELEASE = "LIBERER";
    public static final String REFUND = "REMBOURSER";

    /**
     * Décision de l'administrateur sur une remise contestée ou un désistement contesté : libérer les fonds à
     * l'établissement, ou rembourser le client en tout ou en partie (le reste va à l'établissement, commission retenue).
     * Les deux parties sont prévenues ; l'alerte est fermée par l'appelant.
     */
    public void decide(UUID holdId, String choice, Long amount, String note) {
        PurchaseHold hold = holds.lockById(holdId).orElseThrow(SaleErrors::notFound);
        boolean dispute = hold.getStatus() == PurchaseStatus.CONCLUE
                && hold.getDisputedAt() != null
                && hold.getFundsReleasedAt() == null;
        boolean contest = hold.getStatus() == PurchaseStatus.ANNULEE && "CONTESTE".equals(hold.getDepositOutcome());
        if (!dispute && !contest) {
            throw new ApiException(HttpStatus.CONFLICT, "PURCHASE_NO_DISPUTE", "Cet achat n'a rien à trancher.");
        }
        long kept = funds.shares(hold).kept();
        long refund = REFUND.equals(choice) ? (amount == null ? kept : amount) : 0;
        if (refund < 0 || refund > kept || REFUND.equals(choice) && refund == 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    PaymentService.AMOUNT_TOO_HIGH,
                    "Le montant dépasse ce qui est bloqué (" + kept + " FCFA).");
        }
        if (refund > 0) {
            payments.refundAmount(TransactionType.VENTE, hold.getId(), refund, RefundReason.PURCHASE_DECISION);
        }
        if (contest) {
            if (refund == kept && kept > 0) {
                hold.refundDeposit();
            } else {
                hold.keepDeposit();
            }
        }
        funds.release(hold);
        String label = refund == 0
                ? "les fonds sont libérés à l'établissement"
                : refund == kept
                        ? "le client est remboursé de " + SaleNotices.amount(refund)
                        : "le client est remboursé de " + SaleNotices.amount(refund)
                                + ", le reste va à l'établissement";
        String title = titleOf(hold);
        notices.toClient(
                hold.getClientId(),
                TYPE + "_DECISION",
                "sale.decision",
                SaleNotices.CLIENT_PURCHASES,
                title,
                label,
                note);
        notices.toStaff(hold.getParkingId(), TYPE + "_DECISION", "sale.decision", title, label, note);
    }

    /** F-CLI-50 : libellés des achats, pour l'historique des paiements du client. */
    @Transactional(readOnly = true)
    public java.util.Map<UUID, String> references(java.util.Collection<UUID> ids) {
        var found = holds.findAllById(ids);
        var titles =
                listings.titles(found.stream().map(PurchaseHold::getListingId).toList());
        java.util.Map<UUID, String> result = new java.util.HashMap<>();
        found.forEach(hold -> result.put(
                hold.getId(),
                PurchaseVoucherService.reference(hold.getId()) + " · " + titles.getOrDefault(hold.getListingId(), "")));
        return result;
    }

    // ----- lectures -----

    @Transactional(readOnly = true)
    public List<PurchaseHold> ofClient(UUID clientId) {
        return holds.findTop100ByClientIdOrderByCreatedAtDesc(clientId);
    }

    @Transactional(readOnly = true)
    public PurchaseHold oneOfMine(UUID clientId, UUID id) {
        return holds.findById(id)
                .filter(hold -> hold.getClientId().equals(clientId))
                .orElseThrow(SaleErrors::notFound);
    }

    @Transactional(readOnly = true)
    public List<PurchaseHold> forParking(UUID userId, UUID parkingId) {
        parkings.require(userId, parkingId, false);
        return holds.findTop100ByParkingIdOrderByCreatedAtDesc(parkingId);
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> titles(List<PurchaseHold> found) {
        return listings.titles(
                found.stream().map(PurchaseHold::getListingId).distinct().toList());
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> clientNames(List<PurchaseHold> found) {
        return notices.names(
                found.stream().map(PurchaseHold::getClientId).distinct().toList());
    }

    @Transactional(readOnly = true)
    public String parkingName(UUID parkingId) {
        return parkingNames.nameOf(parkingId).orElse("");
    }

    @Transactional(readOnly = true)
    public String fundsState(PurchaseHold hold) {
        return funds.state(hold);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<PaymentService.CashQuestion> cashQuestion(PurchaseHold hold) {
        return payments.pendingCashQuestion(TransactionType.VENTE, hold.getId());
    }

    // ----- interne -----

    private PurchaseHold mine(UUID clientId, UUID id) {
        return holds.lockById(id)
                .filter(hold -> hold.getClientId().equals(clientId))
                .orElseThrow(SaleErrors::notFound);
    }

    private PurchaseHold ofParking(UUID parkingId, UUID id) {
        return holds.lockById(id)
                .filter(hold -> hold.getParkingId().equals(parkingId))
                .orElseThrow(SaleErrors::notFound);
    }

    private String titleOf(PurchaseHold hold) {
        return listings.titles(List.of(hold.getListingId())).getOrDefault(hold.getListingId(), "");
    }
}
