package sn.parkimarket.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy(8);

    @ParameterizedTest
    @ValueSource(strings = {"abcdefg1", "Dakar2026", "été-à-Gorée-7"})
    void sec01_acceptsEightCharactersWithALetterAndADigit(String password) {
        assertThat(policy.accepts(password)).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"abc1234", "abcdefgh", "12345678"})
    void sec01_refusesWeakPasswords(String password) {
        assertThat(policy.accepts(password)).isFalse();
    }

    @Test
    void sec01_refusesWhatBcryptWouldTruncate() {
        assertThat(policy.accepts("a".repeat(71) + "1")).isTrue();
        // 40 lettres accentuées occupent 80 octets.
        assertThat(policy.accepts("é".repeat(40) + "1")).isFalse();
    }
}
