package io.quarkusio;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkusio.htmltest.Matches;
import io.quarkusio.htmltest.HtmlPage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
public class EolPageTest extends HtmlTest {

    @Test
    void eolPageHasConsequenceSections() {
        HtmlPage page = visit("/eol/");
        int consequenceCount = page.locator(".eol-consequence").count();
        assertTrue(consequenceCount >= 2,
                "Expected at least 2 EOL consequence sections but found " + consequenceCount);
    }

    @Test
    void eolPageMentionsLts() {
        HtmlPage page = visit("/eol/");
        String text = page.locator(".eol-band").textContent();
        assertTrue(text.contains("LTS"),
                "EOL page should mention LTS releases");
    }

    @Test
    void eolPageHasEolTable() {
        HtmlPage page = visit("/eol/");
        Matches table = page.locator(".eol-table-band .releases-table");
        assertTrue(table.exists(), "EOL table should be present");
        int rowCount = page.locator(".eol-table-band .releases-table tbody tr").count();
        assertTrue(rowCount >= 5,
                "Expected at least 5 EOL releases in the table but found " + rowCount);
    }

    @Test
    void eolPageHasCommercialSupportSection() {
        HtmlPage page = visit("/eol/");
        Matches providers = page.locator(".eol-provider");
        assertTrue(providers.count() >= 2,
                "Expected at least two EOL support providers but found " + providers.count());
    }

    @Test
    void eolPageHasViewAllReleasesButton() {
        HtmlPage page = visit("/eol/");
        Matches cta = page.locator(".eol-cta a[href*='/releases/']");
        assertTrue(cta.count() >= 1,
                "Expected a 'View all releases' button linking to /releases/");
    }
}
