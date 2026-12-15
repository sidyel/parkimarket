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
        Refund refund = refunds.save(new Refund(payment.getId(), payment.getAmount(), reason.label(), null));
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
        notices.refunded(payment, reason, done);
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

    /** F-PRO-34, 8.4 étape 3 : « Espèces reçues ». Le montant reçu fait foi. */
    public Payment collectCash(
            TransactionType type, UUID transactionId, long received, PaymentChannel channel, UUID byUser) {
        Payment payment = payments.lockCash(type, transactionId)
                .orElseThrow(() ->
                        new ApiException(HttpStatus.CONFLICT, NOTHING_TO_COLLECT, "Aucun encaissement n'est attendu."));
        payment.collect(received, channel, byUser, clock.instant());
        return payment;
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

    /** Sans réponse du client sous le délai des réglages (72 h), l'encaissement est considéré comme confirmé. */
    public int autoConfirmCash() {
        Instant now = clock.instant();
        var due = payments.dueForAutoConfirmation(
                now.minus(java.time.Duration.ofHours(settings.getInt("payment.client_confirmation_hours"))),
                org.springframework.data.domain.PageRequest.of(0, 200));
        due.forEach(payment -> payment.clientAnswered(true, true, now));
        return due.size();
    }

    /**
     * La transaction ne sera pas honorée (refus, sans réponse) : le paiement en attente est annulé et ce qui a été payé
     * en ligne est remboursé en totalité.
     */
    public void closeTransaction(TransactionType type, UUID transactionId, RefundReason reason) {
        for (Payment payment : payments.findByTransactionTypeAndTransactionId(type, transactionId)) {
            switch (payment.getStatus()) {
                case INITIE -> payment.cancel();
                case EN_ATTENTE_ESPECES -> payment.cancelCash();
                case SUCCES -> refundInFull(payment, reason);
                default -> {
                    // déjà terminé
                }
            }
        }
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
