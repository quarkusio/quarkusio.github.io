package io.quarkusio.htmltest;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MatchesTest {

    private static String innerText(String bodyHtml) {
        return new Matches(Jsoup.parse("<html><body>" + bodyHtml + "</body></html>").select("body"), "body")
                .innerText();
    }

    @Test
    void collapsesWhitespaceAndBreaksAtBlocks() {
        assertEquals("Hello world\nNext para", innerText("<p>Hello   <b>world</b> </p><p> Next\n para</p>"));
    }

    @Test
    void separatesTableCellsWithTabs() {
        assertEquals("a\tb\nc\td", innerText("<table><tr><td>a </td><td>b</td></tr><tr><th>c</th><td>d</td></tr></table>"));
    }

    @Test
    void keepsWhitespaceInPre() {
        assertEquals("x  y\n  z", innerText("<pre>x  y\n  z</pre>"));
    }

    @Test
    void skipsTemplatesAndHiddenElements() {
        assertEquals("shown", innerText("<p>shown</p><template><p>{{ never }}</p></template><div hidden>## nope</div>"));
    }
}
