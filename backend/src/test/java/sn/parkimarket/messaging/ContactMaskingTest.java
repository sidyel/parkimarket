package sn.parkimarket.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import sn.parkimarket.messaging.application.ContactMasking;

/** Option C : numéros sénégalais (+221, 77, 78, 76, 70, 75), numéros internationaux et e-mails, à l'affichage. */
class ContactMaskingTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "771234567",
                "77 123 45 67",
                "77.123.45.67",
                "77-123-45-67",
                "771 234 567",
                "78 123 45 67",
                "76 123 45 67",
                "70 123 45 67",
                "75 123 45 67",
                "+221771234567",
                "+221 77 123 45 67",
                "00221 77 123 45 67",
                "221771234567",
                "(+221) 77 123 45 67"
            })
    void aSenegaleseNumberKeepsOnlyItsOperatorPrefix(String number) {
        String masked = ContactMasking.mask("Appelle " + number + " merci");

        assertThat(masked).matches("Appelle (\\+221 )?7[05678] ••• •• •• merci");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "+33 6 12 34 56 78",
                "+33612345678",
                "0033 6 12 34 56 78",
                "+1 202 555 0143",
                "+44 7911 123456",
                "06 12 34 56 78"
            })
    void anInternationalNumberIsFullyMasked(String number) {
        assertThat(ContactMasking.mask("Mon numéro " + number + ".")).isEqualTo("Mon numéro ••• ••• •••.");
    }

    @Test
    void anEmailAddressIsMasked() {
        assertThat(ContactMasking.mask("écris à awa.diop+test@mail-sn.example.com svp"))
                .isEqualTo("écris à ••••@•••• svp");
    }

    @Test
    void amountsDatesAndReferencesAreLeftAlone() {
        String text = "Prix 20 000 000 FCFA, 8 000 000, acompte 500000, le 2026-12-17 à 10 h, réf RES-20261217";

        assertThat(ContactMasking.mask(text)).isEqualTo(text);
    }

    @Test
    void severalContactsInOneMessageAreAllMasked() {
        assertThat(ContactMasking.mask("77 123 45 67 / 78 765 43 21 / a@b.sn"))
                .isEqualTo("77 ••• •• •• / 78 ••• •• •• / ••••@••••");
    }

    @Test
    void aTextWithoutContactIsUnchanged() {
        assertThat(ContactMasking.mask("Bonjour, le véhicule est-il libre ?"))
                .isEqualTo("Bonjour, le véhicule est-il libre ?");
        assertThat(ContactMasking.mask("")).isEmpty();
        assertThat(ContactMasking.mask(null)).isNull();
    }
}
