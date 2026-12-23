package sn.parkimarket.auth.application;

import java.util.List;

public record RegistrationOptions(
        List<String> smsCountries, int passwordMinLength, int otpLength, boolean termsPublished) {}
