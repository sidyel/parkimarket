package sn.parkimarket.payment.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.payment.application.PaymentGateway.Verified;
import sn.parkimarket.payment.application.PaymentTransactions.PaidOutcome;
import sn.parkimarket.payment.application.PaymentTransactions.Payable;
import sn.parkimarket.payment.domain.Payment;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.payment.domain.PaymentPurpose;
import sn.parkimarket.payment.domain.PaymentStatus;
import sn.parkimarket.payment.domain.Refund;
import sn.parkimarket.payment.domain.RefundReason;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.payment.infrastructure.PaymentRepository;
import sn.parkimarket.payment.infrastructure.RefundRepository;

/**
 * Paiement en ligne (8.6) : démarrage idempotent, confirmation par l'agrégateur, paiement tardif et remboursement
 * automatique. Les montants viennent de la transaction, jamais du client.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PaymentService {

    public static final String PROVIDER_UNAVAILABLE = "PAYMENT_PROVIDER_UNAVAILABLE";
    public static final String IDEMPOTENCY_KEY_REUSED = "IDEMPOTENCY_KEY_REUSED";
    public static final String PAYMENT_IN_PROGRESS = "PAYMENT_IN_PROGRESS";
    public static final String NOT_CONFIRMABLE = "PAYMENT_NOT_CONFIRMABLE";
    public static final String NOTHING_TO_COLLECT = "NOTHING_TO_COLLECT";

    /** Vue d'un paiement pour son payeur. */
    public record View(
            String reference,
            UUID transactionId,
            PaymentStatus status,
            long amount,
            PaymentChannel channel,
            String checkoutUrl,
            Instant expiresAt,
            Instant createdAt) {}

    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final PaymentGateways gateways;
    private final List<PaymentTransactions> transactionPorts;
    private final PaymentNotices notices;
    private final sn.parkimarket.finance.application.CommissionService commissions;
    private final sn.parkimarket.admin.application.AdminAlertService alerts;
    private final sn.parkimarket.admin.application.SettingService settings;
    private final sn.parkimarket.admin.application.AuditService audit;
    private final Clock clock;

    /**
     * @param idempotencyKey fournie par l'application du client : le même appel répété renvoie le même paiement
     */
    public View initiate(
            UUID payerId, TransactionType type, UUID transactionId, PaymentChannel channel, String idempotencyKey) {
        payments.lockKey("payment-initiate:" + payerId + ":" + idempotencyKey);
        var existing = payments.findByPayerIdAndIdempotencyKey(payerId, idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), type, transactionId, channel);
        }
        PaymentTransactions port = port(type);
        Payable payable = port.payable(transactionId, payerId, clock.instant());
        PaymentGateway gateway = gateways.active()
                .orElseThrow(() -> new ApiException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        PROVIDER_UNAVAILABLE,
                        "Le paiement en ligne est indisponible."));
        // Un nouveau choix remplace le paiement resté en attente (autre moyen de paiement, autre appareil).
        for (Payment pending :
                payments.findByTransactionTypeAndTransactionIdAndStatus(type, transactionId, PaymentStatus.INITIE)) {
            pending.cancel();
        }
        payments.flush();
        Payment payment = new Payment(
                reference(),
                type,
                transactionId,
                payerId,
                payable.parkingId(),
                payable.purpose(),
                gateway.provider().toUpperCase(java.util.Locale.ROOT),
                channel,
                payable.amount(),
                idempotencyKey);
        var checkout = gateway.initiate(
                new PaymentGateway.Request(payment.getReference(), payable.amount(), channel, payable.description()));
        payment.started(checkout.providerRef(), checkout.checkoutUrl());
        try {
            payments.saveAndFlush(payment);
        } catch (DataIntegrityViolationException ex) {
            // Deux appels simultanés : la clé, ou le paiement en cours, existe déjà.
            throw new ApiException(
                    HttpStatus.CONFLICT, PAYMENT_IN_PROGRESS, "Un paiement est déjà en cours pour cette réservation.");
        }
        return view(payment, payable.expiresAt());
    }

    @Transactional(readOnly = true)
    public View get(UUID payerId, String reference) {
        Payment payment = payments.findByReferenceAndPayerId(reference, payerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        return view(payment, null);
    }

    /** Pour la simulation en développement : le paiement de ce payeur. */
    @Transactional(readOnly = true)
    public Payment owned(UUID payerId, String reference) {
        return payments.findByReferenceAndPayerId(reference, payerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
    }

    /** Délai dépassé : le paiement en attente est annulé, il pourra encore aboutir en retard. */
    public void cancelPending(TransactionType type, UUID transactionId) {
        payments.findByTransactionTypeAndTransactionIdAndStatus(type, transactionId, PaymentStatus.INITIE)
                .forEach(Payment::cancel);
    }

    /** Verrouille puis traite le résultat que l'agrégateur confirme (SEC-07). */
    public void settle(String reference, Verified verified) {
        Payment payment = payments.lockByReference(reference).orElseThrow();
        switch (verified.status()) {
            case SUCCESS -> confirm(payment);
            case FAILED -> fail(payment);
            case PENDING -> {
                // Rien à faire : un autre événement suivra.
            }
        }
    }

    public Payment lock(String reference) {
        return payments.lockByReference(reference).orElse(null);
    }

    private void confirm(Payment payment) {
        if (payment.getStatus() != PaymentStatus.INITIE && payment.getStatus() != PaymentStatus.ANNULE) {
            return; // déjà confirmé, échoué ou remboursé : le même résultat reçu deux fois ne change rien
        }
        boolean wasCancelled = payment.getStatus() == PaymentStatus.ANNULE;
        PaymentTransactions port = port(payment.getTransactionType());
        PaidOutcome outcome = port.onPaid(payment.getTransactionId());
        payment.succeed(clock.instant());
        if (outcome != PaidOutcome.REFUND_REQUIRED) {
            // Un paiement remplacé par une nouvelle clé puis confirmé : celui de remplacement n'a plus d'objet.
            payments
                    .findByTransactionTypeAndTransactionIdAndStatus(
                            payment.getTransactionType(), payment.getTransactionId(), PaymentStatus.INITIE)
                    .stream()
                    .filter(other -> !other.getId().equals(payment.getId()))
                    .forEach(Payment::cancel);
        }
        switch (outcome) {
            case PAID -> {
                if (wasCancelled) {
                    log.warn("Paiement {} confirmé après son annulation", payment.getReference());
                }
            }
            case REINSTATED -> notices.reinstated(payment, "");
            case REFUND_REQUIRED -> refundInFull(payment, RefundReason.LATE_PAYMENT);
        }
    }

    private void fail(Payment payment) {
        if (payment.getStatus() != PaymentStatus.INITIE) {
            return;
        }
        payment.fail();
        port(payment.getTransactionType()).onFailed(payment.getTransactionId());
    }

    /** Rembourse la totalité d'un paiement reçu quand il n'y a plus rien à acheter, et prévient le client. */
    private void refundInFull(Payment payment, RefundReason reason) {
        refund(payment, payment.getAmount() - refundedSoFar(payment), reason.label(), reason, null);
    }

    /**
     * Rembourse une part d'un paiement par l'agrégateur. Un refus est gardé (remboursement `ECHOUE`), le client est
     * prévenu qu'il est en cours de traitement et l'alerte « À traiter » de l'administrateur s'ouvre (F-ADM-36).
     */
    private boolean refund(Payment payment, long amount, String label, RefundReason reason, UUID requestedBy) {
        if (amount <= 0) {
            return true;
        }
        long already = refundedSoFar(payment);
        Refund refund = refunds.save(new Refund(payment.getId(), amount, label, requestedBy));
        PaymentGateway gateway = gateways.named(payment.getProvider()).orElse(null);
        boolean done = false;
        if (gateway != null) {
            var result = gateway.refund(payment.getProviderRef(), amount, payment.getReference());
            if (result.succeeded()) {
                refund.succeeded(result.providerRef());
                payment.refunded(already + amount >= payment.getAmount());
                alerts.resolve("REFUND_FAILED", payment.getId());
                done = true;
            }
        }
        if (!done) {
            refund.failed();
            log.error("Remboursement du paiement {} à traiter par l'administrateur", payment.getReference());
            alerts.open(
                    "REFUND_FAILED",
                    "PAYMENT",
                    payment.getId(),
                    payment.getParkingId(),
                    "Remboursement de " + amount + " FCFA refusé pour le paiement " + payment.getReference());
        }
        notices.refunded(payment, amount, reason, done);
        return done;
    }

    private long refundedSoFar(Payment payment) {
        return refunds.findByPaymentId(payment.getId()).stream()
                .filter(refund -> refund.getStatus() == sn.parkimarket.payment.domain.RefundStatus.REUSSI)
                .mapToLong(Refund::getAmount)
                .sum();
    }

    private static boolean paidOnline(Payment payment) {
        return payment.getStatus() == PaymentStatus.SUCCES
                || payment.getStatus() == PaymentStatus.PARTIELLEMENT_REMBOURSE;
    }

    /** Ce qui reste à rendre pour atteindre `percent` % de ce que le client a payé en ligne. */
    private long toRefund(Payment payment, int percent) {
        return Math.max(0, payment.getAmount() * percent / 100 - refundedSoFar(payment));
    }

    /**
     * Annulation (9.3) : les paiements en attente sont annulés, y compris le paiement direct à encaisser (RG-22), et
     * `percent` % de chaque somme payée en ligne est remboursé.
     *
     * @return total remboursé, en FCFA
     */
    public long cancelTransaction(TransactionType type, UUID transactionId, int percent, RefundReason reason) {
        long total = 0;
        for (Payment payment : payments.findByTransactionTypeAndTransactionId(type, transactionId)) {
            if (payment.getStatus() == PaymentStatus.INITIE) {
                payment.cancel();
            } else if (payment.getStatus() == PaymentStatus.EN_ATTENTE_ESPECES) {
                payment.cancelCash();
            } else if (paidOnline(payment)) {
                long due = toRefund(payment, percent);
                if (refund(payment, due, reason.label(), reason, null)) {
                    total += due;
                }
            }
        }
        return total;
    }

    /** Ce qui serait remboursé si on annulait maintenant (sans rien changer). */
    @Transactional(readOnly = true)
    public long refundable(TransactionType type, UUID transactionId, int percent) {
        return payments.findByTransactionTypeAndTransactionId(type, transactionId).stream()
                .filter(PaymentService::paidOnline)
                .mapToLong(payment -> toRefund(payment, percent))
                .sum();
    }

    /** Un encaissement direct rendu au client : son paiement et ce qui a été reçu. */
    public record ReturnedCash(UUID paymentId, long amount) {}

    /**
     * RG-21 : annulation d'une réservation dont le paiement direct est déjà encaissé. L'établissement rend les espèces ;
     * le paiement ne compte plus parmi les sommes reçues.
     */
    public List<ReturnedCash> returnCollectedCash(TransactionType type, UUID transactionId, Instant when) {
        List<ReturnedCash> returned = new ArrayList<>();
        for (Payment payment : payments.findByTransactionTypeAndTransactionId(type, transactionId)) {
            if (payment.getStatus() == PaymentStatus.ENCAISSE && payment.getReceiptRejectedAt() == null) {
                payment.cashReturned(when);
                returned.add(new ReturnedCash(
                        payment.getId(), payment.getReceivedAmount() == null ? 0 : payment.getReceivedAmount()));
            }
        }
        return returned;
    }

    @Transactional(readOnly = true)
    public boolean hasCollectedCash(TransactionType type, UUID transactionId) {
        return payments.findByTransactionTypeAndTransactionId(type, transactionId).stream()
                .anyMatch(payment -> payment.getStatus() == PaymentStatus.ENCAISSE);
    }

    /** @param paid payé en ligne ; @param refunded déjà rendu ; @param cashReceived encaissé en direct */
    public record OnlineMoney(long paid, long refunded, long cashReceived) {}

    @Transactional(readOnly = true)
    public OnlineMoney onlineMoney(TransactionType type, UUID transactionId) {
        long paid = 0;
        long refunded = 0;
        long cash = 0;
        for (Payment payment : payments.findByTransactionTypeAndTransactionId(type, transactionId)) {
            if (paidOnline(payment) || payment.getStatus() == PaymentStatus.REMBOURSE) {
                paid += payment.getAmount();
                refunded += refundedSoFar(payment);
            } else if (payment.getStatus() == PaymentStatus.ENCAISSE
                    && payment.getReceivedAmount() != null
                    && payment.getReceiptRejectedAt() == null) {
                cash += payment.getReceivedAmount();
            }
        }
        return new OnlineMoney(paid, refunded, cash);
    }

    /**
     * Décision de l'administrateur sur un achat contesté : rembourse {@code amount} FCFA sur les paiements en ligne de la
     * transaction, dans l'ordre de leur création.
     *
     * @return ce qui a été remboursé
     */
    public long refundAmount(TransactionType type, UUID transactionId, long amount, RefundReason reason) {
        long left = amount;
        for (Payment payment : payments.findByTransactionTypeAndTransactionId(type, transactionId)) {
            if (left <= 0 || !paidOnline(payment)) {
                continue;
            }
            long part = Math.min(left, payment.getAmount() - refundedSoFar(payment));
            if (part > 0 && refund(payment, part, reason.label(), reason, null)) {
                left -= part;
            } else if (part > 0) {
                left -= part; // refus de l'agrégateur : l'alerte « Remboursement refusé » s'ouvre (F-ADM-36)
            }
        }
        return amount - left;
    }

    public record RefundOutcome(PaymentStatus status, boolean succeeded, long refundedTotal) {}

    public static final String NOT_REFUNDABLE = "PAYMENT_NOT_REFUNDABLE";
    public static final String AMOUNT_TOO_HIGH = "REFUND_AMOUNT_TOO_HIGH";

    /** F-ADM-36 : remboursement manuel, total ou partiel, motif obligatoire, audité. */
    public RefundOutcome manualRefund(UUID adminId, String reference, Long amount, String reason, String ip) {
        Payment payment = payments.lockByReference(reference)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (!paidOnline(payment)) {
            throw new ApiException(HttpStatus.CONFLICT, NOT_REFUNDABLE, "Ce paiement n'est pas remboursable.");
        }
        long before = refundedSoFar(payment);
        long remaining = payment.getAmount() - before;
        long value = amount == null ? remaining : amount;
        if (value <= 0 || value > remaining) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    AMOUNT_TOO_HIGH,
                    "Le montant dépasse ce qui reste à rembourser (" + remaining + " FCFA).");
        }
        String statusBefore = payment.getStatus().name();
        boolean done = refund(payment, value, reason, RefundReason.MANUAL, adminId);
        long after = refundedSoFar(payment);
        audit.record(
                "PAYMENT_REFUND",
                "PAYMENT",
                payment.getId(),
                java.util.Map.of("status", statusBefore, "refunded", before),
                java.util.Map.of(
                        "status", payment.getStatus().name(),
                        "refunded", after,
                        "amount", value,
                        "succeeded", done,
                        "reason", reason),
                ip);
        return new RefundOutcome(payment.getStatus(), done, after);
    }

    /** 8.4, étape 1 : le paiement direct attendu à l'établissement, créé avec la réservation. */
    public Payment requestCash(
            TransactionType type,
            UUID transactionId,
            UUID payerId,
            UUID parkingId,
            PaymentPurpose purpose,
            long amount) {
        return payments.save(Payment.cashDue(reference(), type, transactionId, payerId, parkingId, purpose, amount));
    }

    /**
     * F-CLI-27 : le supplément d'une prolongation payé directement à l'établissement. Il s'ajoute à l'encaissement encore
     * attendu, ou devient un nouvel encaissement (pour ne pas compter deux fois l'acompte d'une réservation mixte).
     */
    public void addCashDue(TransactionType type, UUID transactionId, UUID payerId, UUID parkingId, long extra) {
        payments.lockCash(type, transactionId)
                .ifPresentOrElse(
                        payment -> payment.increaseCashDue(extra),
                        () -> requestCash(
                                type, transactionId, payerId, parkingId, PaymentPurpose.FRAIS_SUPPLEMENTAIRES, extra));
    }

    /** F-PRO-34, 8.4 étape 3 : « Espèces reçues ». Le montant reçu fait foi. */
    public Payment collectCash(
            TransactionType type,
            UUID transactionId,
            long received,
            PaymentChannel channel,
            UUID byUser,
            Instant receivedAt) {
        Payment payment = payments.lockCash(type, transactionId)
                .orElseThrow(() ->
                        new ApiException(HttpStatus.CONFLICT, NOTHING_TO_COLLECT, "Aucun encaissement n'est attendu."));
        payment.collect(received, channel, byUser, receivedAt);
        return payment;
    }

    /** Un paiement tel que l'administration le montre (F-ADM-02). */
    public record AdminView(
            String reference,
            TransactionType transactionType,
            UUID transactionId,
            String purpose,
            PaymentStatus status,
            long amount,
            Long receivedAmount,
            Boolean clientConfirmed,
            boolean receiptRejected) {}

    @Transactional(readOnly = true)
    public java.util.Optional<AdminView> adminView(UUID paymentId) {
        return payments.findById(paymentId).map(PaymentService::adminView);
    }

    @Transactional(readOnly = true)
    public List<AdminView> adminViews(TransactionType type, UUID transactionId) {
        return payments.findByTransactionTypeAndTransactionId(type, transactionId).stream()
                .sorted(java.util.Comparator.comparing(Payment::getCreatedAt))
                .map(PaymentService::adminView)
                .toList();
    }

    private static AdminView adminView(Payment payment) {
        return new AdminView(
                payment.getReference(),
                payment.getTransactionType(),
                payment.getTransactionId(),
                payment.getPurpose().name(),
                payment.getStatus(),
                payment.getAmount(),
                payment.getReceivedAmount(),
                payment.getClientConfirmed(),
                payment.getReceiptRejectedAt() != null);
    }

    /** Un encaissement déclaré par l'établissement, sur lequel le client n'a pas encore répondu. */
    public record CashQuestion(String reference, long amount) {}

    /** 8.4, étape 5 : la question « Avez-vous bien payé X FCFA ? » en attente de réponse, s'il y en a une. */
    @Transactional(readOnly = true)
    public java.util.Optional<CashQuestion> pendingCashQuestion(TransactionType type, UUID transactionId) {
        return payments.findByTransactionTypeAndTransactionId(type, transactionId).stream()
                .filter(payment -> payment.getStatus() == PaymentStatus.ENCAISSE
                        && payment.getClientConfirmed() == null
                        && payment.getReceivedAmount() != null)
                .findFirst()
                .map(payment -> new CashQuestion(payment.getReference(), payment.getReceivedAmount()));
    }

    /** 8.4, étape 5 : le client confirme ; un « non » alerte l'administrateur et bloque la commission. */
    public View confirmCash(UUID clientId, String reference, boolean paid) {
        Payment payment = payments.lockByReference(reference)
                .filter(found -> found.getPayerId().equals(clientId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (payment.getStatus() != PaymentStatus.ENCAISSE || payment.getClientConfirmed() != null) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_CONFIRMABLE, "Ce paiement n'attend pas votre confirmation.");
        }
        payment.clientAnswered(paid, false, clock.instant());
        if (!paid) {
            commissions.block(payment.getId(), "Le client conteste l'encaissement");
            alerts.open(
                    "CASH_PAYMENT_DISPUTED",
                    "PAYMENT",
                    payment.getId(),
                    payment.getParkingId(),
                    "Le client conteste avoir payé " + payment.getReceivedAmount() + " FCFA (" + reference + ")");
        }
        return view(payment, null);
    }

    /**
     * 8.4, étape 5 : le délai de réponse du client est passé, l'encaissement est considéré comme confirmé. L'appelant
     * connaît l'heure limite, enregistrée sur la transaction.
     *
     * @return nombre d'encaissements confirmés ; 0 si le client a déjà répondu
     */
    public int autoConfirmCash(TransactionType type, UUID transactionId) {
        Instant now = clock.instant();
        var waiting = payments.findByTransactionTypeAndTransactionId(type, transactionId).stream()
                .filter(payment ->
                        payment.getStatus() == PaymentStatus.ENCAISSE && payment.getClientConfirmed() == null)
                .toList();
        waiting.forEach(payment -> payment.clientAnswered(true, true, now));
        return waiting.size();
    }

    /** 8.5 : un paiement direct est-il encore attendu pour cette transaction ? */
    @Transactional(readOnly = true)
    public boolean cashAwaited(TransactionType type, UUID transactionId) {
        return payments.findByTransactionTypeAndTransactionId(type, transactionId).stream()
                .anyMatch(payment -> payment.getStatus() == PaymentStatus.EN_ATTENTE_ESPECES);
    }

    /**
     * La transaction ne sera pas honorée (refus, sans réponse) : le paiement en attente est annulé et ce qui a été payé
     * en ligne est remboursé en totalité.
     */
    public void closeTransaction(TransactionType type, UUID transactionId, RefundReason reason) {
        cancelTransaction(type, transactionId, 100, reason);
    }

    /** Client absent : l'encaissement direct attendu est annulé. */
    public void cancelCash(TransactionType type, UUID transactionId) {
        payments.lockCash(type, transactionId).ifPresent(Payment::cancelCash);
    }

    private View replay(Payment existing, TransactionType type, UUID transactionId, PaymentChannel channel) {
        if (existing.getTransactionType() != type
                || !existing.getTransactionId().equals(transactionId)
                || existing.getChannel() != channel) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    IDEMPOTENCY_KEY_REUSED,
                    "Cette clé d'idempotence a déjà servi pour une autre demande.");
        }
        return view(existing, null);
    }

    private PaymentTransactions port(TransactionType type) {
        Map<TransactionType, PaymentTransactions> byType =
                transactionPorts.stream().collect(Collectors.toMap(PaymentTransactions::type, Function.identity()));
        PaymentTransactions port = byType.get(type);
        if (port == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, ErrorCode.BAD_REQUEST, "Ce type de paiement n'est pas géré.");
        }
        return port;
    }

    private String reference() {
        return "PAY-%d-%06d".formatted(BusinessTime.toLocal(clock.instant()).getYear(), payments.nextNumber());
    }

    private static View view(Payment payment, Instant expiresAt) {
        return new View(
                payment.getReference(),
                payment.getTransactionId(),
                payment.getStatus(),
                payment.getAmount(),
                payment.getChannel(),
                payment.getCheckoutUrl(),
                expiresAt,
                payment.getCreatedAt());
    }
}
