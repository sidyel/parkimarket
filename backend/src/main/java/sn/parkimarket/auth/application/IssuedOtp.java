package sn.parkimarket.auth.application;

import java.time.Instant;
import sn.parkimarket.auth.domain.OtpChannel;

public record IssuedOtp(OtpChannel channel, String target, Instant expiresAt) {}
