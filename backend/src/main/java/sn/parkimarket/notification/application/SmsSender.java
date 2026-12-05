package sn.parkimarket.notification.application;

/** Envoi de SMS ; le fournisseur reste à choisir (cahier des charges 12.1). */
public interface SmsSender {

    /** @param phone numéro au format E.164 */
    void send(String phone, String message);
}
