package io.quarkusio;

import java.time.LocalDate;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Disabled;
import io.quarkusio.htmltest.Matches;
import io.quarkusio.htmltest.HtmlPage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
public class ReleasesPageTest extends HtmlTest {

    @Test
    void releasesTableHasKeyColumns() {
        HtmlPage page = visit("/releases/");
        String headerText = page.locator(".releases-table thead").textContent();
        Matches headers = page.locator(".releases-table thead th");
        assertTrue(headers.count() >= 4,
                "Expected at least 4 table columns but found " + headers.count());
        assertTrue(headerText.contains("Release"), "Table should have a Release column");
        assertTrue(headerText.contains("Support"), "Table should have a support-related column");
    }

    @Test
    void releasesTableHasSubstantialContent() {
        HtmlPage page = visit("/releases/");
        int rowCount = page.locator(".releases-table tbody tr.release-row").count();
        assertTrue(rowCount >= 10,
                "Expected at least 10 release rows but found " + rowCount);
    }

    @Test
    void ltsCalloutIsPresent() {
        HtmlPage page = visit("/releases/");
        Matches callout = page.locator(".lts-callout");
        assertTrue(callout.exists(), "LTS callout should be present");
    }

    @Test
    void ltsCalloutHasActionableLink() {
        HtmlPage page = visit("/releases/");
        Matches links = page.locator(".lts-callout a");
        assertTrue(links.count() >= 1,
                "LTS callout should contain at least one link");
        String href = links.first().getAttribute("href");
        assertNotNull(href, "LTS callout link should have an href");
        assertFalse(href.isBlank(), "LTS callout link href should not be blank");
    }

    @Test
    void releaseTableHasLtsBadges() {
        HtmlPage page = visit("/releases/");
        int ltsCount = page.locator(".release-badge.lts").count();
        assertTrue(ltsCount >= 2,
                "Expected at least 2 LTS badges but found " + ltsCount);
    }

    @Test
    void releaseTableHasUpcomingRelease() {
        HtmlPage page = visit("/releases/");
        Matches upcoming = page.locator("tr.release-upcoming");
        assertTrue(upcoming.count() >= 1,
                "Expected at least one upcoming release row");
        Matches badge = upcoming.locator(".release-status-badge.upcoming");
        assertTrue(badge.count() >= 1,
                "Upcoming release should have an upcoming status badge");
    }

    @Test
    void enterpriseSupportColumnHasBadges() {
        HtmlPage page = visit("/releases/");
        int rhbqCount = page.locator(".releases-table .release-support-badge.rhbq").count();
        assertTrue(rhbqCount >= 1,
                "Expected at least one RHBQ badge but found " + rhbqCount);
    }

    @Test
    void eolFilterDefaultsToChecked() {
        HtmlPage page = visit("/releases/");
        Matches checkbox = page.locator("#hide-eol");
        assertTrue(checkbox.isChecked(),
                "Hide EOL checkbox should be checked by default");
    }

    @Test
    void enterpriseSupportHeaderLinksToSupportPage() {
        HtmlPage page = visit("/releases/");
        Matches link = page.locator(".releases-table thead a[href*='/support/']");
        assertTrue(link.count() >= 1,
                "Enterprise Support header should link to the support page");
    }

    // The timeline tests check structure and invariants, not specific versions or dates,
    // so they keep passing as releases.yaml moves on.

    @Test
    @Disabled("Release timeline is disabled pending discussion (PR #3386)")
    void timelineSupportViewIsRendered() {
        HtmlPage page = visit("/releases/");
        assertEquals(1, page.locator(".tl[data-view=support] svg.tl-plot").count());
        assertTrue(page.locator("#tl-support .tl-row").count() >= 2,
                "Support view should have at least the stream lane and one release row");
        assertTrue(page.locator("#tl-support .tl-seg--community").count() >= 1);
    }

    @Test
    @Disabled("Release timeline is disabled pending discussion (PR #3386)")
    void timelineLtsRowsHaveCommunitySegment() {
        HtmlPage page = visit("/releases/");
        Matches lts = page.locator("#tl-support .tl-row[data-lts]");
        assertTrue(lts.count() >= 1);
        String rangeStart = page.locator("#tl-support").getAttribute("data-range-start");
        for (int i = 0; i < lts.count(); i++) {
            // A long-EOL LTS kept visible only by vendor/NES support has its community period
            // entirely before the view's range, so there is nothing to draw.
            String eol = lts.nth(i).getAttribute("data-eol");
            if (eol != null && eol.compareTo(rangeStart) < 0) {
                continue;
            }
            // Likewise one whose community and vendor support have both ended, and which is kept only by
            // open-ended support (HeroDevs, IBM), is drawn with just that bar.
            if (eol != null && eol.compareTo(LocalDate.now().toString()) < 0
                    && lts.nth(i).getAttribute("data-supported") == null) {
                continue;
            }
            assertTrue(lts.nth(i).locator(".tl-seg--community").count() >= 1,
                    "LTS row should have a community segment");
        }
    }

    @Test
    @Disabled("Release timeline is disabled pending discussion (PR #3386)")
    void timelineFullViewIsCompactButReachesFurtherBack() {
        HtmlPage page = visit("/releases/");
        int supportStart = Integer.parseInt(page.locator("#tl-support").getAttribute("data-range-start").substring(0, 4));
        int allStart = Integer.parseInt(page.locator("#tl-all").getAttribute("data-range-start").substring(0, 4));
        assertTrue(allStart <= supportStart);
        int rows = page.locator("#tl-all .tl-row").count();
        int tableRows = page.locator("tr.release-row").count();
        assertTrue(rows < tableRows, "Full view (" + rows + " rows) should be more compact than one row per release ("
                + tableRows + ")");
    }

    @Test
    @Disabled("Release timeline is disabled pending discussion (PR #3386)")
    void timelineTodayLineIsPositioned() {
        HtmlPage page = visit("/releases/");
        String x1 = page.locator("#tl-support .tl-today").getAttribute("x1");
        assertNotNull(x1);
        assertTrue(x1.endsWith("%"));
        Double.parseDouble(x1.substring(0, x1.length() - 1));
    }

    @Test
    void upcomingReleaseShowsPlannedDateOrDashInTable() {
        HtmlPage page = visit("/releases/");
        Matches upcoming = page.locator("tr.release-upcoming");
        org.junit.jupiter.api.Assumptions.assumeTrue(upcoming.count() > 0, "No upcoming release in the data");
        String text = upcoming.first().locator("td").nth(1).textContent().trim();
        assertTrue(text.matches("—|\\d{2} [A-Z][a-z]{2} \\d{4}\\s*\\(planned\\)"), "Unexpected released cell: " + text);
    }

    @Test
    void openEndedTimelineBarsUseFadeGradient() {
        HtmlPage page = visit("/releases/");
        Matches bars = page.locator("#tl-support .tl-seg--open-ended rect");
        org.junit.jupiter.api.Assumptions.assumeTrue(bars.count() > 0, "No open-ended bars in the data");
        for (int i = 0; i < bars.count(); i++) {
            String fill = bars.nth(i).getAttribute("fill");
            assertTrue(fill != null && fill.startsWith("url(#"), "Open-ended bar should fill with a fade gradient but had: " + fill);
        }
    }
}
