package sn.parkimarket.auth.application;

import java.time.Duration;

/** Ce qui part vers le destinataire d'un code fraîchement créé. */
@FunctionalInterface
public interface CodeDelivery {

    void deliver(String code, Duration validity);
}
