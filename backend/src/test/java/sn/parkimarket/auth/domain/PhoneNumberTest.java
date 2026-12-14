package sn.parkimarket.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import sn.parkimarket.common.phone.PhoneNumber;

class PhoneNumberTest {

    @ParameterizedTest
    @CsvSource({
        "+221 77 123 45 67, +221771234567, SN",
        "+221-33-823-45-67, +221338234567, SN",
        "+33 6 12 34 56 78, +33612345678, FR",
        "+1 (202) 456-1111, +12024561111, US"
    })
    void fCli01_normalizesInternationalNumbersToE164(String input, String e164, String region) {
        assertThat(PhoneNumber.parse(input)).contains(new PhoneNumber(e164, region));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"771234567", "00221771234567", "+221 12", "+221 77 123 45", "+999 123456789", "+abc"})
    void fCli01_refusesInvalidOrIncompleteNumbers(String input) {
        assertThat(PhoneNumber.parse(input)).isEmpty();
    }
}
