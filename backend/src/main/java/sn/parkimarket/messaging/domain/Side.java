package sn.parkimarket.messaging.domain;

/** Un côté de la conversation : le client, ou l'établissement (propriétaire et gestionnaires actifs). */
public enum Side {
    CLIENT,
    STAFF;

    public Side other() {
        return this == CLIENT ? STAFF : CLIENT;
    }
}
