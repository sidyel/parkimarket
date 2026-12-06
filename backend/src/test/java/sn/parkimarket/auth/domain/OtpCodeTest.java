package sn.parkimarket.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OtpCodeTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final int MAX = 5;

    private final OtpCode code = new OtpCode(
            UUID.randomUUID(),
            "+221771234567",
            "192.0.2.10",
            OtpChannel.SMS,
            OtpPurpose.INSCRIPTION,
            "123456",
            NOW.plus(Duration.ofMinutes(10)));

    @Test
    void sec05_acceptsTheRightCodeOnlyOnce() {
        assertThat(attempt("123456", NOW)).isEqualTo(OtpCheck.ACCEPTED);
        assertThat(attempt("123456", NOW)).isEqualTo(OtpCheck.EXPIRED);
    }

    @Test
    void sec05_expiresAfterItsValidity() {
        assertThat(attempt("123456", NOW.plus(Duration.ofMinutes(10)))).isEqualTo(OtpCheck.EXPIRED);
    }

    @Test
    void sec05_locksAfterFiveWrongAttempts() {
        for (int i = 1; i < MAX; i++) {
            assertThat(attempt("000000", NOW)).isEqualTo(OtpCheck.WRONG);
        }
        assertThat(attempt("000000", NOW)).isEqualTo(OtpCheck.TOO_MANY_ATTEMPTS);
        assertThat(attempt("123456", NOW)).isEqualTo(OtpCheck.TOO_MANY_ATTEMPTS);
        assertThat(code.getAttempts()).isEqualTo(MAX);
    }

    @Test
    void sec05_aRevokedCodeNoLongerWorks() {
        code.revoke(NOW);

        assertThat(attempt("123456", NOW)).isEqualTo(OtpCheck.EXPIRED);
    }

    /** Dans ce test, le « hachage » est le code lui-même. */
    private OtpCheck attempt(String candidate, Instant at) {
        return code.attempt(candidate::equals, at, MAX);
    }
}
