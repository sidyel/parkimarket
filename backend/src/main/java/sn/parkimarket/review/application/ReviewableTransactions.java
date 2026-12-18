package sn.parkimarket.review.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Une transaction terminée sur laquelle son auteur peut donner un avis ; chaque module de transaction l'implémente. */
public interface ReviewableTransactions {

    /** @param finishedAt fin de la transaction : le délai pour déposer l'avis court depuis cet instant */
    record Reviewable(UUID parkingId, UUID listingId, Instant finishedAt) {}

    /** LOCATION ou VENTE. */
    String type();

    /** La transaction de ce client, si elle est terminée. */
    Optional<Reviewable> finished(UUID authorId, UUID transactionId);
}
