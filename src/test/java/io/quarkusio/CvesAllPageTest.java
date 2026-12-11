package io.quarkusio;

import static org.junit.jupiter.api.Assertions.*;

import com.microsoft.playwright.Locator;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

@QuarkusTest
public class CvesAllPageTest extends BrowserTest {

    @Test
    void cvesTableHasKeyColumnsAndSubstantialContent() {
        page.navigate(baseUrl + "/cves/");
        String headerText = page.locator(".cves-table thead").textContent();
        assertTrue(headerText.contains("ID"));
        assertTrue(headerText.contains("Published"));
        assertTrue(headerText.contains("Severity"));
        assertTrue(headerText.contains("Summary"));

        int rowCount = page.locator(".cves-table tbody tr.cve-row").count();
        assertTrue(rowCount >= 100, "Expected at least 100 CVE rows but found " + rowCount);
    }

    @Test
    void rowsAreSortedNewestFirstByPublishedDate() {
        page.navigate(baseUrl + "/cves/");
        Locator rows = page.locator(".cves-table tbody tr.cve-row");
        String firstId = rows.nth(0).getAttribute("id");
        assertNotNull(firstId);
        String prev = null;
        int sample = Math.min(10, rows.count());
        for (int i = 0; i < sample; i++) {
            String detailId = rows.nth(i).getAttribute("data-detail-id");
            Locator dateEl = page.locator("#" + detailId + " .cve-detail-date");
            if (dateEl.count() == 0)
                continue;
            String iso = dateEl.textContent().replace("Published", "").trim();
            if (prev != null) {
                assertTrue(prev.compareTo(iso) >= 0, "Expected descending date order but " + prev + " < " + iso);
            }
            prev = iso;
        }
    }

    @Test
    void clickingRowExpandsAndCollapsesDetails() {
        page.navigate(baseUrl + "/cves/");
        Locator firstRow = page.locator(".cves-table tbody tr.cve-row:not(.cve-hidden)").first();
        String detailId = firstRow.getAttribute("data-detail-id");
        Locator detail = page.locator("#" + detailId);

        assertFalse(detail.isVisible(), "Detail row should be collapsed by default");
        firstRow.click();
        assertTrue(detail.isVisible(), "Detail row should expand on click");
        assertEquals("true", firstRow.locator(".cve-expand-btn").getAttribute("aria-expanded"));

        firstRow.click();
        assertFalse(detail.isVisible(), "Detail row should collapse on second click");
    }

    @Test
    void pendingCvesAreExcludedByDefaultAndCanBeSelected() {
        page.navigate(baseUrl + "/cves/");
        page.locator("#cve-filter-menu summary").click();
        Locator includePending = page.locator("#cve-include-pending");
        assertFalse(includePending.isChecked(), "Include pending assessments should be unchecked by default");

        int totalPending = page.locator(".cves-table tbody tr.cve-row.cve-pending").count();
        int visiblePending = page.locator(".cves-table tbody tr.cve-row.cve-pending:not(.cve-hidden)").count();
        assertEquals(0, visiblePending, "Pending rows should be hidden by default");

        page.locator("#cve-include-deps").check();
        includePending.check();
        int shownPending = page.locator(".cves-table tbody tr.cve-row.cve-pending:not(.cve-hidden)").count();
        assertEquals(totalPending, shownPending, "Checking pending assessments should reveal all pending rows");
    }

    @Test
    void softLinkByCveAndGhsaHashExpandsAndHighlightsRow() {
        page.navigate(baseUrl + "/cves/#CVE-2024-1597");
        Locator row = page.locator("tr.cve-row#cve-2024-1597");
        assertEquals(1, row.count());
        assertTrue(row.evaluate("el => el.classList.contains('is-highlighted')").equals(true),
                "Target row should be highlighted when linked by CVE hash");
        assertTrue(page.locator("#details-cve-2024-1597").isVisible(),
                "Target detail row should auto-expand when linked by CVE hash");

        page.navigate(baseUrl + "/cves/#ghsa-24rp-q3w6-vc56");
        assertTrue(row.evaluate("el => el.classList.contains('is-highlighted')").equals(true),
                "Target row should be highlighted when linked by GHSA hash");
        assertTrue(page.locator("#details-cve-2024-1597").isVisible(),
                "Target detail row should auto-expand when linked by GHSA hash");
    }

    @Test
    void defaultsToQuarkusCoreAndIncludeDepsExpandsRows() {
        page.navigate(baseUrl + "/cves/");
        page.locator("#cve-filter-menu summary").click();
        Locator includeDeps = page.locator("#cve-include-deps");
        assertFalse(includeDeps.isChecked(), "Third-party dependencies should be unchecked by default");

        int coreCount = page.locator(".cves-table tbody tr.cve-row:not(.cve-hidden)").count();
        includeDeps.check();
        int allCount = page.locator(".cves-table tbody tr.cve-row:not(.cve-hidden)").count();
        assertTrue(coreCount > 0 && allCount > coreCount,
                "Including third-party dependencies should expand visible rows (" + coreCount + " -> " + allCount
                        + ")");
    }

    @Test
    void versionFilterSupportsExplicitVersionAndRangeSyntaxAndQueryParams() {
        page.navigate(baseUrl + "/cves/?version=3.33.1");
        page.locator("#cve-filter-menu summary").click();
        assertEquals("3.33.1", page.locator("#cve-version-filter").inputValue());
        int coreFor3331 = page.locator(".cves-table tbody tr.cve-row:not(.cve-hidden)").count();
        assertTrue(coreFor3331 >= 1, "Expected at least one Quarkus core CVE affecting 3.33.1");
        assertEquals(1, page.locator("tr.cve-row#cve-2026-39852:not(.cve-hidden)").count(),
                "CVE-2026-39852 should match version filter 3.33.1");

        // Range syntax: >=3.33.0, <3.33.5
        page.locator("#cve-version-filter").fill(">=3.33.0, <3.33.5");
        assertEquals(1, page.locator("tr.cve-row#cve-2026-39852:not(.cve-hidden)").count(),
                "CVE-2026-39852 should match range >=3.33.0, <3.33.5");

        // Shorthand dot-dot range: 3.33.0..3.33.5
        page.locator("#cve-version-filter").fill("3.33.0..3.33.5");
        assertEquals(1, page.locator("tr.cve-row#cve-2026-39852:not(.cve-hidden)").count(),
                "CVE-2026-39852 should match range 3.33.0..3.33.5");
    }

    @Test
    void pageNeverUsesBannedSupportTerminology() {
        page.navigate(baseUrl + "/cves/");
        String uiChrome = page
                .evaluate(
                        """
                                () => {
                                  const parts = [];
                                  document.querySelectorAll('.cves-all-band > .width-12-12 > p, .cves-filter, .cve-release-subheading, .cve-maintained-clear, .cve-disclosure-summary')
                                    .forEach(el => parts.push(el.textContent || ''));
                                  return parts.join(' ').toLowerCase();
                                }
                                """)
                .toString();
        assertFalse(uiChrome.contains("support"),
                "CVE page UI chrome should use 'maintained' terminology instead of 'support'");
    }

    @Test
    void cnaAdvisoryLinksToDedicatedDetailPageWithFullProse() {
        page.navigate(baseUrl + "/cves/#CVE-2026-87743");
        Locator detailRow = page.locator("#details-cve-2026-87743");
        assertTrue(detailRow.isVisible(), "CVE-2026-87743 should auto-expand from hash");

        Locator fullLink = detailRow.locator(".cve-detail-page-link");
        assertTrue(fullLink.isVisible(), "CNA advisory should show Full advisory link");
        assertEquals("/cves/detail/cve-2026-87743/", fullLink.getAttribute("href"));

        page.navigate(baseUrl + "/cves/detail/cve-2026-87743/");
        String bodyText = page.locator("main").textContent();
        assertTrue(bodyText.contains("CVE-2026-87743"));
        assertTrue(bodyText.contains("Quarkus Security Advisory"));
        assertTrue(bodyText.contains("CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:U/C:H/I:N/A:N"));
        assertTrue(bodyText.contains("CWE-551"));
        assertTrue(bodyText.contains("path normalization"));
        assertTrue(bodyText.contains("3.27.5.3"));
        assertTrue(bodyText.contains("Affected Quarkus Releases"),
                "CNA advisory detail page should show evaluated Affected Quarkus Releases");
        assertTrue(bodyText.contains("3.33.3.3"),
                "CNA advisory detail page should show 3.33 LTS fix release 3.33.3.3");
        assertFalse(bodyText.toLowerCase().contains("support"),
                "Advisory detail page should use 'maintained' terminology instead of 'support'");
    }

    @Test
    void includeFixedCheckboxTogglesAdvisoriesFixedInAllMaintainedStreams() {
        page.navigate(baseUrl + "/cves/");
        page.locator("#cve-filter-menu summary").click();
        Locator includeFixed = page.locator("#cve-include-fixed");
        assertTrue(includeFixed.isVisible());
        assertTrue(includeFixed.isChecked(), "Fixed in maintained streams should be checked by default");

        int before = page.locator("tbody tr.cve-row:not(.cve-hidden)").count();
        includeFixed.uncheck();
        int after = page.locator("tbody tr.cve-row:not(.cve-hidden)").count();
        assertTrue(after < before, "Unchecking Fixed in maintained streams should reduce visible rows (" + after + " vs " + before + ")");

        int fixedStillVisible = page
                .locator("tbody tr.cve-row:not(.cve-hidden)[data-pending='false'][data-unfixed-maintained='false']")
                .count();
        assertEquals(0, fixedStillVisible, "No fixed-in-maintained-streams advisory should remain visible");
    }

    @Test
    void showImpactOnBranchMapSummonsModalWithHighlightedNodes() {
        page.navigate(baseUrl + "/cves/#CVE-2024-1597");
        Locator btn = page.locator("#details-cve-2024-1597 .cve-show-tree-btn");
        assertTrue(btn.isVisible(), "Show impact on branch map button should be visible in expanded CVE details");

        btn.click();
        Locator dialog = page.locator("#cve-tree-dialog");
        assertTrue(dialog.isVisible(), "Clicking Show impact on branch map should open the tree modal");
        Locator banner = page.locator("#cve-modal-banner");
        assertTrue(banner.isVisible(), "Modal should show the selected advisory banner");
        assertTrue(banner.textContent().contains("CVE-2024-1597"));

        int stations = page.locator("#cve-modal-svg .tube-station").count();
        int highlightedEdges = page
                .locator("#cve-modal-svg .tube-edge--affected, #cve-modal-svg .tube-edge--affected-pre").count();
        assertTrue(stations >= 400, "Modal should render full single-root tree, found " + stations);
        assertTrue(highlightedEdges >= 1, "Modal should highlight affected track edges");
        assertEquals(1, page.locator("#cve-modal-svg .tube-disclosure-marker").count(),
                "Modal should display the CVE disclosure marker line");

        page.locator("#cve-tree-dialog-close").click();
        assertFalse(dialog.isVisible(), "Clicking close should dismiss the tree modal");
    }

    @Test
    void pageHasNoHorizontalOverflowOnMobile() {
        page.setViewportSize(400, 800);
        page.navigate(baseUrl + "/cves/");
        Object overflow = page
                .evaluate("() => document.documentElement.scrollWidth > document.documentElement.clientWidth");
        assertEquals(false, overflow);
    }
}
