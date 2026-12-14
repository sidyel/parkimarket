package sn.parkimarket.common.phone;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat;
import java.util.Optional;

/**
 * Numéro international valide.
 *
 * @param e164 forme enregistrée, par exemple {@code +221771234567}
 * @param region code pays ISO 3166-1, par exemple {@code SN}
 */
public record PhoneNumber(String e164, String region) {

    /** Le numéro doit porter son indicatif ({@code +...}) ; espaces et tirets sont tolérés. */
    public static Optional<PhoneNumber> parse(String input) {
        if (input == null || !input.strip().startsWith("+")) {
            return Optional.empty();
        }
        PhoneNumberUtil util = PhoneNumberUtil.getInstance();
        try {
            var parsed = util.parse(input.strip(), null);
            String region = util.getRegionCodeForNumber(parsed);
            if (!util.isValidNumber(parsed) || region == null || parsed.hasExtension()) {
                return Optional.empty();
            }
            return Optional.of(new PhoneNumber(util.format(parsed, PhoneNumberFormat.E164), region));
        } catch (NumberParseException ex) {
            return Optional.empty();
        }
    }
}
