package sn.parkimarket.payment.application;

import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.payment.domain.Payment;
import sn.parkimarket.payment.infrastructure.WebhookEvents;

/**
 * Notification de l'agrégateur (8.6, SEC-07) : signature vérifiée, événement enregistré une seule fois, puis montant,
 * référence et statut redemandés à l'agrégateur avant toute validation. Une erreur de traitement annule aussi
 * l'enregistrement de l'événement : l'agrégateur le renverra.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PaymentWebhookService {

    public static final String INVALID_SIGNATURE = "INVALID_SIGNATURE";
    public static final String ALERT_TYPE = "PAYMENT_WEBHOOK_MISMATCH";

    public enum Result {
        PROCESSED,
        DUPLICATE,
        IGNORED
    }

    private final PaymentGateways gateways;
    private final WebhookEvents events;
    private final PaymentService payments;
    private final sn.parkimarket.admin.application.AdminAlertService alerts;

    public Result handle(String provider, byte[] body, String signature) {
        PaymentGateway gateway = gateways.named(provider)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (signature == null || !gateway.verifySignature(body, signature)) {
            log.warn("Webhook de paiement refusé : signature invalide ({})", provider);
            throw new ApiException(HttpStatus.UNAUTHORIZED, INVALID_SIGNATURE, "Signature invalide.");
        }
        PaymentGateway.Event event;
        try {
            event = gateway.parse(body);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.BAD_REQUEST, "Événement illisible.");
        }
        if (!events.register(gateway.provider(), event.eventId(), new String(body, StandardCharsets.UTF_8))) {
            return Result.DUPLICATE;
        }
        Payment payment = payments.lock(event.reference());
        if (payment == null || payment.getProviderRef() == null) {
            return ignored(
                    gateway, event, "Référence inconnue", "attendu : aucun paiement connu sous cette référence", null);
        }
        PaymentGateway.Verified verified = gateway.fetch(payment.getProviderRef());
        if (verified == null
                || !payment.getReference().equals(verified.reference())
                || !payment.getProviderRef().equals(verified.providerRef())
                || payment.getAmount() != verified.amount()) {
            log.warn(
                    "Webhook de paiement ignoré : montant, référence ou identifiant différents ({})",
                    event.reference());
            return ignored(
                    gateway,
                    event,
                    "Montant, référence ou identifiant différents de l'agrégateur",
                    "montant attendu : " + payment.getAmount() + " FCFA",
                    verified == null ? null : verified.amount());
        }
        payments.settle(payment.getReference(), verified);
        events.processed(gateway.provider(), event.eventId());
        return Result.PROCESSED;
    }

    /**
     * 8.6, SEC-07 : un événement signé mais incohérent est gardé et signalé « À traiter », une seule fois : l'événement
     * n'est enregistré qu'une fois, un rejeu donne {@code DUPLICATE}. L'alerte ne contient aucune donnée personnelle.
     */
    private Result ignored(
            PaymentGateway gateway, PaymentGateway.Event event, String error, String expected, Long received) {
        events.failed(gateway.provider(), event.eventId(), error);
        String reference = event.reference() == null
                ? "?"
                : event.reference().substring(0, Math.min(60, event.reference().length()));
        alerts.open(
                ALERT_TYPE,
                "WEBHOOK",
                java.util.UUID.nameUUIDFromBytes(
                        (gateway.provider() + ":" + event.eventId()).getBytes(StandardCharsets.UTF_8)),
                null,
                "Notification de paiement incohérente, référence " + reference + " : " + expected + ", montant reçu : "
                        + (received == null ? "inconnu" : received + " FCFA"));
        return Result.IGNORED;
    }
}
