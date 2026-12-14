package sn.parkimarket.auth.application;

import sn.parkimarket.notification.application.SecurityAlertNotifier.Change;

/**
 * Alerte à envoyer : à l'e-mail s'il y en a un, sinon au téléphone.
 *
 * @param support coordonnées de l'assistance à indiquer, ou {@code null}
 */
record SecurityAlertRaised(Change change, String email, String phone, String support) {}
