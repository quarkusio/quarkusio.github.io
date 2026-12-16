package io.quarkusio;

import io.quarkus.test.junit.QuarkusTest;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
public class ReleasesPageBrowserTest extends BrowserTest {

    @Test
    void uncheckingEolFilterShowsAllReleases() {
        page.navigate(baseUrl + "/releases/");
        Locator checkbox = page.locator("#hide-eol");
        checkbox.uncheck();
        int hidden = page.locator("tr.release-row.release-hidden").count();
        assertEquals(0, hidden,
                "No releases should be hidden after unchecking the filter");
    }

    @Test
    void eolFilterHidesRowsWithExpiredEnterpriseSupport() {
        page.navigate(baseUrl + "/releases/");
        Locator eolWithoutSupport = page.locator("tr.release-row.release-hidden:not([data-supported])");
        assertTrue(eolWithoutSupport.count() > 0,
                "Releases past both community and enterprise EOL should be hidden by default");
        for (int i = 0; i < eolWithoutSupport.count(); i++) {
            String eol = eolWithoutSupport.nth(i).getAttribute("data-eol");
            assertNotNull(eol, "Hidden row should have a data-eol attribute");
            assertFalse(eolWithoutSupport.nth(i).isVisible(),
                    "Row with expired enterprise support (eol=" + eol + ") should not be visible");
        }
    }

    @Test
    @Disabled("Release timeline is disabled pending discussion (PR #3386)")
    void timelineTooltipShowsOnHoverAndHighlightsTableRow() {
        page.navigate(baseUrl + "/releases/");
        Locator seg = page.locator("#tl-support .tl-row[data-lts] .tl-seg--community").first();
        String version = seg.getAttribute("data-version");
        seg.hover();
        Locator tooltip = page.locator(".tl-tooltip");
        assertTrue(tooltip.isVisible());
        assertTrue(tooltip.textContent().contains("Released"));
        assertEquals(1, page.locator("tr.release-row[data-version='" + version + "'].is-highlighted").count(),
                "Matching table row should be highlighted");
    }

    @Test
    @Disabled("Release timeline is disabled pending discussion (PR #3386)")
    void timelineToggleSwitchesViews() {
        page.navigate(baseUrl + "/releases/");
        page.locator("[data-timeline-toggle=all]").click();
        assertTrue(page.locator("#tl-all").isVisible());
        assertFalse(page.locator("#tl-support").isVisible());
        assertEquals("true", page.locator("[data-timeline-toggle=all]").getAttribute("aria-pressed"));
    }

    @Test
    void timelineHasNoHorizontalPageScroll() {
        page.setViewportSize(400, 800);
        page.navigate(baseUrl + "/releases/");
        Object overflow = page.evaluate("() => document.documentElement.scrollWidth > document.documentElement.clientWidth");
        assertEquals(false, overflow);
    }

    @Test
    @Disabled("Release timeline is disabled pending discussion (PR #3386)")
    void timelineHasNoNativeTooltipWhenJsRuns() {
        page.navigate(baseUrl + "/releases/");
        assertEquals(0, page.locator(".tl .tl-seg > title").count());
        String label = page.locator("#tl-support .tl-seg").first().getAttribute("aria-label");
        assertTrue(label != null && !label.isBlank(), "Segments should keep an aria-label");
    }

    @Test
    void eolFilterHidesUnsupportedReleases() {
        page.navigate(baseUrl + "/releases/");
        Locator hidden = page.locator("tr.release-row.release-hidden");
        assertTrue(hidden.count() > 0,
                "Some EOL releases should be hidden by default");
    }

    @Test
    void eolFilterDoesNotHideSupportedReleases() {
        page.navigate(baseUrl + "/releases/");
        Locator supportedRows = page.locator("tr.release-row[data-supported='true']");
        for (int i = 0; i < supportedRows.count(); i++) {
            assertFalse(supportedRows.nth(i).evaluate("el => el.classList.contains('release-hidden')").equals(true),
                    "Rows with enterprise support should not be hidden by the EOL filter");
        }
    }
}
