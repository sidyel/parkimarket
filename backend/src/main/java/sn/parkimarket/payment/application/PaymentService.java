package sn.parkimarket.payment.application;

import java.time.Clock;
import java.time.Instant;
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
    static final String LATE_REFUND_REASON = "Paiement reçu après l'expiration : dates plus disponibles";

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
                PaymentPurpose.TOTAL,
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
        switch (outcome) {
            case PAID -> {
                if (wasCancelled) {
                    log.warn("Paiement {} confirmé après son annulation", payment.getReference());
                }
            }
            case REINSTATED -> notices.reinstated(payment, "");
            case REFUND_REQUIRED -> autoRefund(payment);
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
    private void autoRefund(Payment payment) {
        Refund refund = refunds.save(new Refund(payment.getId(), payment.getAmount(), LATE_REFUND_REASON, null));
        PaymentGateway gateway = gateways.named(payment.getProvider()).orElse(null);
        boolean done = false;
        if (gateway != null) {
            var result = gateway.refund(payment.getProviderRef(), payment.getAmount(), payment.getReference());
            if (result.succeeded()) {
                refund.succeeded(result.providerRef());
                payment.refunded();
                done = true;
            }
        }
        if (!done) {
            refund.failed();
            log.error(
                    "Remboursement automatique du paiement {} à traiter par l'administrateur", payment.getReference());
        }
        notices.refunded(payment, "", done);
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
