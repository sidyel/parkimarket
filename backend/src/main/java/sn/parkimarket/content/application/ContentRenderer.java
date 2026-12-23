package sn.parkimarket.content.application;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SEC-09 : le texte d'une page est écrit dans un format simple (titres « ## », listes « - », gras « ** », liens
 * « [texte](adresse) »). Tout le reste, balises comprises, est échappé : aucun HTML saisi n'atteint le navigateur.
 * Seuls les liens http, https, mailto, tel et les adresses du site sont conservés.
 */
public final class ContentRenderer {

    private static final Pattern LINK = Pattern.compile("\\[([^\\]]{1,200})]\\(([^)\\s]{1,500})\\)");
    private static final Pattern BOLD = Pattern.compile("\\*\\*([^*]{1,300})\\*\\*");
    private static final Pattern SAFE_TARGET =
            Pattern.compile("^(https?://|mailto:|tel:|/(?!/)).*", Pattern.CASE_INSENSITIVE);

    private ContentRenderer() {}

    /** Retire les caractères de contrôle (sauf retour à la ligne et tabulation) et normalise les fins de ligne. */
    public static String clean(String text) {
        return text.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replaceAll("[\\p{Cntrl}&&[^\n\t]]", "")
                .strip();
    }

    public static String html(String body) {
        StringBuilder out = new StringBuilder();
        boolean inList = false;
        StringBuilder paragraph = new StringBuilder();
        for (String raw : clean(body).split("\n", -1)) {
            String line = raw.strip();
            boolean item = line.startsWith("- ");
            if (!item && inList) {
                out.append("</ul>\n");
                inList = false;
            }
            if (line.isEmpty()) {
                flush(out, paragraph);
            } else if (line.startsWith("#")) {
                flush(out, paragraph);
                int level = line.startsWith("###") ? 3 : 2;
                out.append("<h")
                        .append(level)
                        .append('>')
                        .append(inline(line.replaceFirst("^#+\\s*", "")))
                        .append("</h")
                        .append(level)
                        .append(">\n");
            } else if (item) {
                flush(out, paragraph);
                if (!inList) {
                    out.append("<ul>\n");
                    inList = true;
                }
                out.append("<li>").append(inline(line.substring(2).strip())).append("</li>\n");
            } else {
                if (!paragraph.isEmpty()) {
                    paragraph.append(' ');
                }
                paragraph.append(line);
            }
        }
        if (inList) {
            out.append("</ul>\n");
        }
        flush(out, paragraph);
        return out.toString();
    }

    /** Texte brut de la page, sans mise en forme : description des moteurs de recherche. */
    public static String excerpt(String body, int max) {
        String plain = LINK.matcher(clean(body))
                .replaceAll("$1")
                .replaceAll("(?m)^(#+\\s*|- )", "")
                .replace("**", "")
                .replaceAll("[<>]", "")
                .replaceAll("\\s+", " ")
                .strip();
        return plain.length() <= max ? plain : plain.substring(0, max - 1).stripTrailing() + "…";
    }

    private static void flush(StringBuilder out, StringBuilder paragraph) {
        if (!paragraph.isEmpty()) {
            out.append("<p>").append(inline(paragraph.toString())).append("</p>\n");
            paragraph.setLength(0);
        }
    }

    private static String inline(String text) {
        String escaped = escape(text);
        Matcher link = LINK.matcher(escaped);
        StringBuilder out = new StringBuilder();
        while (link.find()) {
            String target = link.group(2);
            String replacement = SAFE_TARGET.matcher(target).matches()
                    ? "<a href=\"" + target + "\" rel=\"noopener nofollow\">" + link.group(1) + "</a>"
                    : link.group(1);
            link.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        link.appendTail(out);
        return BOLD.matcher(out).replaceAll("<strong>$1</strong>");
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
