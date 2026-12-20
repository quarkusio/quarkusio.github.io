package io.quarkus.cve.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.quarkus.cve.model.CnaAdvisories;
import io.quarkus.cve.model.UnifiedVuln;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CnaAdvisoriesTest {

    @Test
    void readsCnaYamlAndConvertsToQuarkusUnifiedVuln(@TempDir Path tempDir) throws IOException {
        Path yaml = tempDir.resolve("cna-advisories.yaml");
        Files.writeString(yaml, """
                advisories:
                  CVE-2026-87742:
                    severity: HIGH
                    published: "2026-09-17T14:57:44Z"
                    title: "Unbounded message buffering in quarkus-websockets-next"
                    description: |
                      Full prose description of the OOM vulnerability.
                    remediation: |
                      Upgrade to Quarkus 3.33.4 or later.
                    cvss: "CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:U/C:N/I:N/A:H"
                    cwe: "CWE-770"
                    credits:
                      - "Security Researcher"
                    references:
                      - "https://github.com/quarkusio/quarkus/pull/12345"
                    affectedComponents:
                      - component: "io.quarkus:quarkus-websockets-next"
                        range: ">=3.15.0, <3.33.4"
                """);

        CnaAdvisories loaded = CnaAdvisories.read(yaml.toFile());
        List<UnifiedVuln> vulns = loaded.toUnifiedVulns();
        assertEquals(1, vulns.size());

        UnifiedVuln v = vulns.get(0);
        assertEquals(UnifiedVuln.Source.QUARKUS, v.source);
        assertEquals("CVE-2026-87742", v.id);
        assertEquals("CVE-2026-87742", v.cveId);
        assertEquals("HIGH", v.severity);
        assertEquals("2026-09-17T14:57:44Z", v.published);
        assertEquals("Unbounded message buffering in quarkus-websockets-next", v.summary);
        assertTrue(v.details.contains("Full prose description"));
        assertEquals(1, v.affected.size());
        assertEquals("Maven", v.affected.get(0).ecosystem);
        assertEquals("io.quarkus:quarkus-websockets-next", v.affected.get(0).name);
        assertEquals(1, v.affected.get(0).intervals.size());
        assertEquals("3.15.0", v.affected.get(0).intervals.get(0).introduced);
        assertEquals("3.33.4", v.affected.get(0).intervals.get(0).fixed);
    }

    @Test
    void mergeByCveSupplementsExistingGhsaWhileKeepingGhsaId() {
        UnifiedVuln ghsa = new UnifiedVuln();
        ghsa.id = "GHSA-aaaa-bbbb-cccc";
        ghsa.cveId = "CVE-2026-99999";
        ghsa.source = UnifiedVuln.Source.GITHUB;
        ghsa.severity = "MEDIUM";
        ghsa.published = "2026-10-02T00:00:00Z";
        ghsa.summary = "Upstream summary";
        UnifiedVuln.AffectedPkg pkg1 = new UnifiedVuln.AffectedPkg();
        pkg1.ecosystem = "Maven";
        pkg1.name = "io.quarkus:quarkus-core";
        pkg1.intervals.add(UnifiedVuln.parseGitHubRange("<3.33.1"));
        ghsa.affected = List.of(pkg1);

        CnaAdvisories.Entry cnaEntry = new CnaAdvisories.Entry();
        cnaEntry.severity = "HIGH";
        cnaEntry.published = "2026-10-01T00:00:00Z";
        cnaEntry.title = "Quarkus CNA title";
        cnaEntry.description = "Full CNA description";
        CnaAdvisories.AffectedComponent comp = new CnaAdvisories.AffectedComponent();
        comp.component = "io.quarkus:quarkus-core";
        comp.range = ">=3.30.0, <3.33.2";
        cnaEntry.affectedComponents = List.of(comp);
        UnifiedVuln cna = UnifiedVuln.fromCna("CVE-2026-99999", cnaEntry);

        List<UnifiedVuln> merged = ReleaseReportService.mergeByCve(List.of(cna, ghsa));
        assertEquals(1, merged.size());
        UnifiedVuln result = merged.get(0);
        // Keeps GHSA id & GITHUB source so existing cves.yaml keys do not churn
        assertEquals("GHSA-aaaa-bbbb-cccc", result.id);
        assertEquals(UnifiedVuln.Source.GITHUB, result.source);
        // Takes higher severity, earliest date, and both intervals
        assertEquals("HIGH", result.severity);
        assertEquals("2026-10-01T00:00:00Z", result.published);
        assertEquals(2, result.affected.get(0).intervals.size());
    }

    @Test
    void missingOrEmptyFileReturnsEmptyList(@TempDir Path tempDir) throws IOException {
        assertTrue(CnaAdvisories.read(tempDir.resolve("does-not-exist.yaml").toFile()).toUnifiedVulns().isEmpty());
        Path empty = tempDir.resolve("empty.yaml");
        Files.writeString(empty, "advisories: {}\n");
        CnaAdvisories loaded = CnaAdvisories.read(empty.toFile());
        assertNotNull(loaded.advisories);
        assertTrue(loaded.toUnifiedVulns().isEmpty());
        assertNull(UnifiedVuln.parseGitHubRange(""));
    }
}
