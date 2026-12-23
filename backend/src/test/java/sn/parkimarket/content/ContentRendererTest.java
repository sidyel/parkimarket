package sn.parkimarket.content;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import sn.parkimarket.content.application.ContentRenderer;

/** SEC-09, F-ADM-51 : aucun HTML saisi n'atteint le navigateur. */
class ContentRendererTest {

    @Test
    void sec09_aScriptOrAnyTagIsEscaped() {
        String html = ContentRenderer.html("Bonjour <script>alert(1)</script>\n\n<img src=x onerror=alert(1)>");

        assertThat(html).doesNotContain("<script").doesNotContain("<img");
        assertThat(html).contains("&lt;script&gt;").contains("&lt;img src=x onerror=alert(1)&gt;");
    }

    @Test
    void sec09_onlySafeLinksAreKept() {
        String html = ContentRenderer.html("[ok](https://parkimarket.sn/cgu) [interne](/faq) [mail](mailto:a@b.sn) "
                + "[mauvais](javascript:alert(1)) [data](data:text/html,x) [proto](//evil.com)");

        assertThat(html).contains("<a href=\"https://parkimarket.sn/cgu\" rel=\"noopener nofollow\">ok</a>");
        assertThat(html).contains("href=\"/faq\"").contains("href=\"mailto:a@b.sn\"");
        assertThat(html)
                .doesNotContain("javascript:")
                .doesNotContain("data:text")
                .doesNotContain("//evil.com");
        assertThat(html).contains("mauvais").contains("data").contains("proto");
    }

    @Test
    void sec09_aQuoteInALinkCannotLeaveTheAttribute() {
        String html = ContentRenderer.html("[x](https://a.sn/\"onmouseover=\"alert(1))");

        assertThat(html).doesNotContain("\"onmouseover");
    }

    @Test
    void fAdm51_headingsListsParagraphsAndBoldAreRendered() {
        String html =
                ContentRenderer.html("## Titre\n\nPremière ligne\nsuite **gras**\n\n- un\n- deux\n\n### Sous-titre");

        assertThat(html)
                .contains("<h2>Titre</h2>")
                .contains("<p>Première ligne suite <strong>gras</strong></p>")
                .contains("<ul>\n<li>un</li>\n<li>deux</li>\n</ul>")
                .contains("<h3>Sous-titre</h3>");
    }

    @Test
    void fAdm51_theExcerptIsPlainTextAndShort() {
        String excerpt =
                ContentRenderer.excerpt("## Titre\n\n**Gras** et [lien](https://a.sn) " + "mot ".repeat(80), 155);

        assertThat(excerpt)
                .startsWith("Titre Gras et lien mot")
                .hasSizeLessThanOrEqualTo(155)
                .endsWith("…");
        assertThat(excerpt).doesNotContain("#").doesNotContain("**").doesNotContain("](");
    }

    @Test
    void sec09_controlCharactersAreRemoved() {
        assertThat(ContentRenderer.clean("a\u0000b\u0007c\r\nd")).isEqualTo("abc\nd");
    }
}
