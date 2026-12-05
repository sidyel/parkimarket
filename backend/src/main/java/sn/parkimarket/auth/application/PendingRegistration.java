package sn.parkimarket.auth.application;

import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.auth.domain.OtpChannel;

/** @param destination numéro ou adresse masqués */
public record PendingRegistration(UUID registrationId, OtpChannel channel, String destination, Instant expiresAt) {}
