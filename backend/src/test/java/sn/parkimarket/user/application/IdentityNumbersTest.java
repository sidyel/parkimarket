package sn.parkimarket.user.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** SEC-10 : seuls les 4 derniers caractères d'un numéro de pièce restent visibles. */
class IdentityNumbersTest {

    @Test
    void onlyTheLastFourCharactersStayVisible() {
        assertThat(IdentityNumbers.mask("1234567890123")).endsWith("0123").doesNotContain("12345");
        assertThat(IdentityNumbers.mask("AB123456")).isEqualTo("••••3456");
        assertThat(IdentityNumbers.mask("  AB123456 ")).isEqualTo("••••3456");
    }

    @Test
    void aShortNumberIsHiddenEntirely() {
        assertThat(IdentityNumbers.mask("1234")).isEqualTo("••••");
        assertThat(IdentityNumbers.mask("12")).isEqualTo("••");
    }

    @Test
    void noNumberGivesNothing() {
        assertThat(IdentityNumbers.mask(null)).isNull();
        assertThat(IdentityNumbers.mask("  ")).isNull();
    }
}
