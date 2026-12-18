package sn.parkimarket.tracking.application;

import java.time.Instant;

/**
 * API Conversions de Meta (MKT-10), derrière une interface comme tout service externe. Seules des données hachées
 * sont envoyées : jamais de pièce d'identité, de plaque ni de message (15.6).
 */
public interface MetaConversionsGateway {

    /**
     * @param eventId identique à celui du Pixel dans le navigateur : Meta élimine le doublon
     * @param externalIdHash SHA-256 de l'identifiant du client
     * @param value montant en FCFA (XOF, sans décimales)
     */
    record Purchase(
            String pixelId, String eventId, Instant when, String sourceUrl, String externalIdHash, long value) {}

    /**
     * Événement sans montant : {@code AddToWishlist} ou {@code Lead} (MKT-11).
     *
     * @param name nom de l'événement chez Meta
     */
    record Event(String pixelId, String name, String eventId, Instant when, String sourceUrl, String externalIdHash) {}

    /** @throws RuntimeException si l'envoi échoue : l'événement sera retenté plus tard */
    void send(Purchase purchase);

    /** @throws RuntimeException si l'envoi échoue : l'événement sera retenté plus tard */
    void send(Event event);
}
