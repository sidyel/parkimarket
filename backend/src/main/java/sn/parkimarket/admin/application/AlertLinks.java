package sn.parkimarket.admin.application;

import java.util.List;
import sn.parkimarket.admin.domain.AdminAlert;

/** Les éléments concernés par une alerte, avec la page de l'administration qui les montre (F-ADM-02). */
public interface AlertLinks {

    /**
     * @param kind RESERVATION, PAYMENT, PARKING ou OWNER
     * @param reference référence lisible, vide pour un établissement ou un propriétaire
     * @param path adresse de la page dans l'administration
     */
    record Link(String kind, String reference, String path) {}

    List<Link> of(AdminAlert alert);
}
