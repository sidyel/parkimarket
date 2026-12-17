package sn.parkimarket.finance.application;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Numéros lisibles des transactions soldées. Implémenté par le module qui possède la transaction. */
public interface TransactionLabels {

    Map<UUID, String> references(Collection<UUID> transactionIds);
}
