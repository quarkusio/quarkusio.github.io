package io.quarkusio.cves;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.quarkusio.releases.Releases;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CveListTest {

    @Test
    void combinesAdvisoriesAndPendingSortedNewestFirstWithLowercaseAnchors() {
        Cves.Advisory older = new Cves.Advisory(
                "CVE-2024-1597",
                null,
                "CRITICAL",
                "2024-02-21T23:33:43Z",
                "PostgreSQL SQL injection",
                List.of(new Cves.Component("org.postgresql:postgresql", "<42.2.28", null, List.of("42.2.5"))),
                new Cves.AffectedReleases(List.of(new Cves.Piece("3.2.0", List.of("3.2.2")))));

        Cves.Advisory ghsaOnly = new Cves.Advisory(
                null,
                null,
                "HIGH",
                "2025-05-10T10:00:00Z",
                "Quarkus core issue without CVE",
                List.of(new Cves.Component("io.quarkus:quarkus-core", "<3.20.1", true, List.of("3.20.0"))),
                new Cves.AffectedReleases(List.of(new Cves.Piece("3.20.0", List.of("3.20.1")))));

        Cves.Pending newest = new Cves.Pending(
                "CVE-2026-127106",
                "MEDIUM",
                "2026-11-20T17:46:38Z",
                "Deeply nested JSON-B body",
                List.of("io.quarkus:quarkus-rest-jsonb"),
                "https://www.cve.org/CVERecord?id=CVE-2026-127106");

        CveList list = new CveList(
                new Cves(
                        Map.of("GHSA-24rp-q3w6-vc56", older, "GHSA-aaaa-bbbb-cccc", ghsaOnly),
                        List.of(newest),
                        List.of()),
                null,
                null,
                LocalDate.of(2026, 12, 3));

        assertEquals(3, list.totalCount());
        assertEquals(2, list.advisoryCount());
        assertEquals(1, list.pendingCount());
        assertEquals(2, list.coreCount());

        // Sorted newest first
        assertEquals("CVE-2026-127106", list.entries().get(0).primaryId());
        assertTrue(list.entries().get(0).pending());
        assertTrue(list.entries().get(0).core());
        assertEquals("cve-2026-127106", list.entries().get(0).anchorId());
        assertNull(list.entries().get(0).secondaryAnchorId());

        assertEquals("GHSA-aaaa-bbbb-cccc", list.entries().get(1).primaryId());
        assertEquals("ghsa-aaaa-bbbb-cccc", list.entries().get(1).anchorId());
        assertNull(list.entries().get(1).secondaryAnchorId());
        assertTrue(list.entries().get(1).core());

        assertEquals("CVE-2024-1597", list.entries().get(2).primaryId());
        assertEquals("cve-2024-1597", list.entries().get(2).anchorId());
        assertEquals("ghsa-24rp-q3w6-vc56", list.entries().get(2).secondaryAnchorId());
        assertFalse(list.entries().get(2).core());
        assertEquals("21 Feb 2024", list.entries().get(2).publishedDisplay());
        assertEquals("https://www.cve.org/CVERecord?id=CVE-2024-1597", list.entries().get(2).cveLink());
        assertEquals("https://github.com/advisories/GHSA-24rp-q3w6-vc56", list.entries().get(2).ghsaLink());
    }

    @Test
    void collapsesSiblingEolRootsAndSplitsSupportedFromUnsupported() {
        Releases.Entry r021 = new Releases.Entry("0.21", "2019-08-01", null, "2019-09-01", false, false, false, null,
                null, null, null, null,
                List.of(new Releases.MicroEntry("0.21.0", "2019-08-01", null, "bom", false, false, false, null)));
        Releases.Entry r023 = new Releases.Entry("0.23", "2019-09-25", null, "2019-10-12", false, false, false, null,
                null, null, null, "0.21",
                List.of(new Releases.MicroEntry("0.23.0", "2019-09-25", null, "bom", false, false, false, "0.21.0")));
        Releases.Entry r024 = new Releases.Entry("0.24", "2019-10-12", null, "2019-10-16", false, false, false, null,
                null, null, null, "0.21",
                List.of(new Releases.MicroEntry("0.24.0", "2019-10-12", null, "bom", false, false, false, "0.21.0")));
        Releases.Entry r027 = new Releases.Entry("0.27", "2019-10-30", null, "2019-11-04", false, false, false, null,
                null, null, null, "0.21",
                List.of(new Releases.MicroEntry("0.27.0", "2019-10-30", null, "bom", false, false, false, "0.21.0")));
        Releases.Entry r213 = new Releases.Entry("2.13", "2022-09-28", null, "2023-06-01", true, false, false, null,
                null, null, null, "0.21",
                List.of(
                        new Releases.MicroEntry("2.13.7.Final", "2023-02-01", null, "bom", false, false, false, "2.13.6.Final"),
                        new Releases.MicroEntry("2.13.6.Final", "2023-01-01", null, "bom", false, false, false, "0.21.0")));
        Releases.Entry r327 = new Releases.Entry("3.27", "2025-09-10", null, "2026-09-10", true, false, false, null,
                null, null, null, "0.27",
                List.of(
                        new Releases.MicroEntry("3.27.4", "2026-05-04", null, "bom", false, false, false, "3.27.3"),
                        new Releases.MicroEntry("3.27.3", "2026-04-01", null, "bom", false, false, false, "0.27.0")));
        Releases.Entry r333 = new Releases.Entry("3.33", "2026-03-25", null, "2027-03-25", true, false, false, null,
                null, null, null, "3.27",
                List.of(
                        new Releases.MicroEntry("3.33.2", "2026-05-10", null, "bom", false, false, false, "3.33.1"),
                        new Releases.MicroEntry("3.33.1", "2026-04-15", null, "bom", false, false, false, "3.27.3")));

        Releases releases = new Releases(null, null, List.of(), List.of(r333, r327, r213, r027, r024, r023, r021));
        Cves.Advisory adv = new Cves.Advisory(
                "CVE-2026-39852",
                null,
                "HIGH",
                "2026-05-04T17:20:20Z",
                "Historical vulnerability",
                List.of(new Cves.Component("io.quarkus:quarkus-vertx-http", "<3.27.4", true, List.of("0.23.0"))),
                new Cves.AffectedReleases(
                        List.of(
                                new Cves.Piece("0.23.0", List.of()),
                                new Cves.Piece("0.24.0", List.of()),
                                new Cves.Piece("0.27.0", List.of("3.27.4", "3.33.2")),
                                new Cves.Piece("2.13.7.Final", List.of()))));

        CveList list = new CveList(
                new Cves(Map.of("GHSA-test-39852", adv), List.of(), List.of()),
                releases,
                null,
                LocalDate.of(2026, 11, 27));

        CveList.Entry entry = list.entries().get(0);
        // Maintained branch 3.33 LTS is reported separately with its fix release
        assertEquals(1, entry.maintainedImpacts().size());
        assertEquals("3.33 LTS", entry.maintainedImpacts().get(0).branchLabel());
        assertEquals("3.33.1", entry.maintainedImpacts().get(0).firstAffected());
        assertEquals(List.of("3.33.2"), entry.maintainedImpacts().get(0).fixReleases());
        assertFalse(entry.maintainedImpacts().get(0).stillAffected());

        // Maintained vs EOL stream counts
        assertEquals(0, entry.unfixedMaintainedStreamCount());
        assertEquals(1, entry.patchedMaintainedStreamCount());
        assertEquals(5, entry.eolStreamCount());
        assertTrue(entry.affectedReleasesTokens().contains(" 3.33.1 "));
        assertTrue(entry.affectedMinorsTokens().contains(" 3.33 "));

        // 0.23.0 and 0.24.0 collapsed into 0.27.0 -> 3.27.4, 3.33.2
        assertEquals(1, entry.unmaintainedRanges().size());
        assertEquals("0.23.0", entry.unmaintainedRanges().get(0).root());
        assertEquals(List.of("3.27.4", "3.33.2"), entry.unmaintainedRanges().get(0).cuts());

        // Standalone EOL backport root 2.13.7.Final goes to eolUnfixedRoots, never "(no fix release yet)"
        assertEquals(List.of("2.13.7.Final"), entry.eolUnfixedRoots());

        // All 6 affected releases were released before 2026-05-04 disclosure, and fixes exist
        assertEquals(6, entry.preDisclosureCount());
        assertEquals(0, entry.postDisclosureCount());
        assertTrue(entry.fixedByDisclosure());
    }

    @Test
    void mergesCnaAdvisoriesForNewAndSupplementedCvesAndSuppressesPendingDuplicate() {
        Cves.Advisory existingGhsa = new Cves.Advisory(
                "CVE-2026-50559",
                null,
                "HIGH",
                "2026-07-29T15:40:05Z",
                "Path normalization bypass",
                List.of(new Cves.Component("io.quarkus:quarkus-vertx-http", "<3.33.2", true, List.of("3.33.1"))),
                new Cves.AffectedReleases(List.of(new Cves.Piece("3.33.1", List.of("3.33.2")))));
        Cves.Pending pendingNowInCna = new Cves.Pending(
                "CVE-2026-87742",
                "HIGH",
                "2026-09-17T14:57:44Z",
                "Pending summary",
                List.of("io.quarkus:quarkus-websockets-next"),
                "https://www.cve.org/CVERecord?id=CVE-2026-87742");

        CnaAdvisories cna = new CnaAdvisories(Map.of(
                "CVE-2026-50559", new CnaAdvisories.Entry(
                        "HIGH", "2026-07-29T15:40:05Z", "Path normalization bypass",
                        "Full prose for supplemented CVE.", "Upgrade to 3.33.2.",
                        "CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:U/C:H/I:N/A:N", "CWE-22",
                        List.of("Reporter A"), List.of("https://github.com/quarkusio/quarkus/pull/1"),
                        List.of()),
                "CVE-2026-87742", new CnaAdvisories.Entry(
                        "HIGH", "2026-09-17T14:57:44Z", "Unbounded message buffering in websockets-next",
                        "Paragraph one.\n\nParagraph two.", "Upgrade to 3.33.4.",
                        "CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:U/C:N/I:N/A:H", "CWE-770",
                        List.of("Reporter B"), List.of("https://github.com/quarkusio/quarkus/pull/2"),
                        List.of(new CnaAdvisories.AffectedComponent("io.quarkus:quarkus-websockets-next", ">=3.15.0, <3.33.4")))));

        CveList list = new CveList(
                new Cves(Map.of("GHSA-qcxp-gm7m-4j5v", existingGhsa), List.of(pendingNowInCna), List.of()),
                null,
                cna,
                LocalDate.of(2026, 12, 3));

        // Pending duplicate was replaced by the full Quarkus-sourced CNA advisory
        assertEquals(2, list.totalCount());
        assertEquals(0, list.pendingCount());
        assertEquals(2, list.detailViews().size());

        CveList.Entry cnaOnly = list.entries().get(0);
        assertEquals("CVE-2026-87742", cnaOnly.primaryId());
        assertEquals("quarkus", cnaOnly.source());
        assertTrue(cnaOnly.hasDetailPage());
        assertEquals("/cves/detail/cve-2026-87742/", cnaOnly.detailUrl());
        assertFalse(cnaOnly.pending());
        assertTrue(cnaOnly.core());

        CveList.DetailView detail = list.detailByAnchor("cve-2026-87742").orElseThrow();
        assertEquals(List.of("Paragraph one.", "Paragraph two."), detail.descriptionParagraphs());
        assertEquals("CWE-770", detail.cwe());
        assertEquals(List.of("Reporter B"), detail.credits());

        // Supplemented existing GHSA also gets a /cves/detail/ page
        CveList.Entry supplemented = list.entries().get(1);
        assertEquals("CVE-2026-50559", supplemented.primaryId());
        assertTrue(supplemented.hasDetailPage());
        assertEquals("/cves/detail/cve-2026-50559/", supplemented.detailUrl());
    }

    @Test
    void expandsAffectedReleasesFromTreeWhenListIsOmitted() {
        // Lineage: 3.27.0 -> (3.27.1 unscanned) -> 3.27.2 -> 3.27.3 (cut) -> 3.27.4
        //                 \-> 3.28.0 -> 3.28.1
        Releases.Entry r327 = new Releases.Entry("3.27", "2025-09-25", null, "2026-09-25", true, false, false, null,
                null, null, null, null,
                List.of(
                        new Releases.MicroEntry("3.27.4", "2026-02-01", null, "bom", false, false, false, "3.27.3"),
                        new Releases.MicroEntry("3.27.3", "2026-01-15", null, "bom", false, false, false, "3.27.2"),
                        new Releases.MicroEntry("3.27.2", "2025-11-01", null, "bom", false, false, false, "3.27.1"),
                        new Releases.MicroEntry("3.27.1", "2025-10-15", null, "bom", false, false, false, "3.27.0"),
                        new Releases.MicroEntry("3.27.0", "2025-09-25", null, "bom", false, false, false, null)));
        Releases.Entry r328 = new Releases.Entry("3.28", "2025-10-20", null, "2026-01-20", false, false, false, null,
                null, null, null, "3.27",
                List.of(
                        new Releases.MicroEntry("3.28.1", "2025-11-10", null, "bom", false, false, false, "3.28.0"),
                        new Releases.MicroEntry("3.28.0", "2025-10-20", null, "bom", false, false, false, "3.27.0")));
        Releases releases = new Releases(null, null, List.of(), List.of(r328, r327));

        List<Cves.Scanned> scanned = List.of(
                new Cves.Scanned("3.27.0"),
                new Cves.Scanned("3.27.2"),
                new Cves.Scanned("3.27.3"),
                new Cves.Scanned("3.27.4"),
                new Cves.Scanned("3.28.0"),
                new Cves.Scanned("3.28.1"));

        Cves.Advisory adv = new Cves.Advisory(
                "CVE-2026-12345",
                null,
                "HIGH",
                "2026-01-20T00:00:00Z",
                "Tree-only advisory",
                List.of(new Cves.Component("io.quarkus:quarkus-core", "<3.27.3", true, List.of())),
                new Cves.AffectedReleases(List.of(new Cves.Piece("3.27.0", List.of("3.27.3")))));

        CveList list = new CveList(
                new Cves(Map.of("GHSA-tree-only-0001", adv), List.of(), scanned),
                releases,
                null,
                LocalDate.of(2026, 3, 1));

        CveList.Entry entry = list.entries().get(0);
        // 3.27.1 is unscanned so skipped; 3.27.3 is a cut so 3.27.3 & 3.27.4 are excluded;
        // 3.27.2 is reached across unscanned 3.27.1; sorted chronologically.
        assertEquals(List.of("3.27.0", "3.28.0", "3.27.2", "3.28.1"), entry.affectedReleases());
        assertEquals(4, entry.affectedReleases().size());
    }

    @Test
    void aMistakeInACnaAdvisoryRangeFailsAndNamesTheAdvisory() {
        CnaAdvisories cna = new CnaAdvisories(Map.of(
                "CVE-2026-99999", new CnaAdvisories.Entry(
                        "HIGH", "2026-09-17T14:57:44Z", "Typo in the range",
                        "Prose.", "Upgrade.", "CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:U/C:N/I:N/A:H", "CWE-770",
                        List.of(), List.of(),
                        List.of(new CnaAdvisories.AffectedComponent("io.quarkus:quarkus-websockets-next",
                                ">=3.15.0 <3.33.4")))));

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> new CveList(new Cves(Map.of(), List.of(), List.of()), null, cna, LocalDate.of(2026, 12, 3)));

        assertTrue(e.getMessage().contains("CVE-2026-99999"), e.getMessage());
        assertTrue(e.getMessage().contains(">=3.15.0 <3.33.4"), e.getMessage());
        assertTrue(e.getCause() instanceof IllegalArgumentException);
    }
}
