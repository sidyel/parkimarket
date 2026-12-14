package sn.parkimarket.admin.domain;

import java.text.Normalizer;
import java.util.Locale;

/** Partie d'adresse lisible en français (SEO-02) : minuscules, sans accents, séparées par des tirets. */
public final class Slugs {

    private Slugs() {}

    public static String of(String text) {
        // Les ligatures ne se décomposent pas : « Sacré-Cœur » doit donner « sacre-coeur ».
        String lower = text.toLowerCase(Locale.ROOT).replace("œ", "oe").replace("æ", "ae");
        return Normalizer.normalize(lower, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
    }
}
