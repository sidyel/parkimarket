package sn.parkimarket.notification.application;

import java.util.UUID;

/**
 * @param email adresse prouvée, ou {@code null}
 * @param phone numéro joignable par SMS, ou {@code null}
 * @param sms texte court, sans détail sensible
 */
public record Notice(
        UUID userId, String type, String title, String body, String link, String email, String phone, String sms) {}
