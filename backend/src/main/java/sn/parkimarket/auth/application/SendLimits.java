package sn.parkimarket.auth.application;

/** Envois de code autorisés par heure (SEC-04), lus dans les réglages. */
public record SendLimits(int perAddress, int perTarget) {

    boolean allow(long sentFromAddress, long sentToTarget) {
        return sentFromAddress < perAddress && sentToTarget < perTarget;
    }
}
