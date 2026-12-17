package sn.parkimarket.messaging.application;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masque, à l'affichage, les numéros et les adresses e-mail écrits dans un message (option C). Le texte original n'est
 * jamais modifié. Un montant écrit avec des espaces (« 20 000 000 ») n'est pas pris pour un numéro.
 */
public final class ContactMasking {

    public static final String EMAIL_MASK = "••••@••••";
    private static final String SENEGAL_MASK = " ••• •• ••";
    private static final String OTHER_MASK = "••• ••• •••";

    private static final Pattern EMAIL =
            Pattern.compile("[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}-]+(?:\\.[\\p{L}\\p{N}-]+)+");

    /** Une suite de 8 à 15 chiffres, séparés par des espaces, points, tirets ou parenthèses, avec « + » ou « 00 » facultatif. */
    private static final Pattern PHONE = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?<!\\p{L}-)\\(?(?:\\+|00)?\\(?\\d(?:[\\s\\u00a0\\u202f.\\-()]*\\d){7,14}(?![\\p{L}\\p{N}])");

    private static final Pattern AMOUNT = Pattern.compile("\\d{1,3}(?:[\\s\\u00a0\\u202f]\\d{3})+");
    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern SENEGAL_MOBILE = Pattern.compile("(?:(?:\\+|00)?221)?(7[05678]\\d{7})");

    private ContactMasking() {}

    public static String mask(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return maskPhones(EMAIL.matcher(text).replaceAll(EMAIL_MASK));
    }

    private static String maskPhones(String text) {
        Matcher matcher = PHONE.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement(matcher.group())));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String replacement(String found) {
        if (DATE.matcher(found.strip()).matches()) {
            return found;
        }
        String compact = found.replaceAll("[^+\\d]", "");
        Matcher senegal = SENEGAL_MOBILE.matcher(compact);
        if (senegal.matches()) {
            return (compact.startsWith("+") || compact.startsWith("00") || compact.startsWith("221") ? "+221 " : "")
                    + senegal.group(1).substring(0, 2)
                    + SENEGAL_MASK;
        }
        boolean international = compact.startsWith("+") || compact.startsWith("00");
        if (!international && AMOUNT.matcher(found.strip()).matches()) {
            return found;
        }
        return OTHER_MASK;
    }
}
