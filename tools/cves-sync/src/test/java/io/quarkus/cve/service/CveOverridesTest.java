package io.quarkus.cve.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.quarkus.cve.model.CnaAdvisories;
import io.quarkus.cve.model.CveOverrides;
import io.quarkus.cve.model.UnifiedVuln;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CveOverridesTest {

    @Test
    void parsesRangeOverridesAndNotAffectedSuppressions(@TempDir Path tempDir) throws IOException {
        Path yaml = tempDir.resolve("cve-overrides.yaml");
        Files.writeString(yaml, """
                overrides:
                  CVE-2026-93562:
                    severity: MEDIUM
                    published: "2026-09-18T00:00:00Z"
                    summary: "Netty request smuggling"
                    affectedComponents:
                      - component: "io.netty:netty-codec-http"
                        range: "<4.1.138.Final"
                  CVE-2023-6717:
                    notAffected: true
                    reason: "Keycloak Server only"
                """);

        CveOverrides loaded = CveOverrides.read(yaml.toFile());
        assertEquals(Set.of("CVE-2023-6717"), loaded.notAffectedIds());

        List<UnifiedVuln> vulns = loaded.toUnifiedVulns();
        assertEquals(1, vulns.size());
        UnifiedVuln v = vulns.get(0);
        assertEquals(UnifiedVuln.Source.OVERRIDE, v.source);
        assertEquals("CVE-2026-93562", v.id);
        assertEquals("io.netty:netty-codec-http", v.affected.get(0).name);
        assertEquals("4.1.138.Final", v.affected.get(0).intervals.get(0).fixed);
    }

    @Test
    void mergeByCvePrefersUpstreamGhsaOverOverride() {
        UnifiedVuln ghsa = new UnifiedVuln();
        ghsa.id = "GHSA-xxxx-yyyy-zzzz";
        ghsa.cveId = "CVE-2026-93562";
        ghsa.source = UnifiedVuln.Source.GITHUB;
        ghsa.severity = "MEDIUM";
        ghsa.published = "2026-09-18T00:00:00Z";
        ghsa.summary = "Upstream Netty advisory";
        UnifiedVuln.AffectedPkg pkg = new UnifiedVuln.AffectedPkg();
        pkg.ecosystem = "Maven";
        pkg.name = "io.netty:netty-codec-http";
        pkg.intervals.add(UnifiedVuln.parseGitHubRange("<4.1.138.Final"));
        ghsa.affected = List.of(pkg);

        CveOverrides.Entry ov = new CveOverrides.Entry();
        ov.severity = "MEDIUM";
        ov.published = "2026-09-18T00:00:00Z";
        ov.summary = "Override summary";
        CnaAdvisories.AffectedComponent comp = new CnaAdvisories.AffectedComponent();
        comp.component = "io.netty:netty-codec-http";
        comp.range = "<4.1.138.Final";
        ov.affectedComponents = List.of(comp);
        UnifiedVuln overrideVuln = UnifiedVuln.fromOverride("CVE-2026-93562", ov);

        List<UnifiedVuln> merged = ReleaseReportService.mergeByCve(List.of(overrideVuln, ghsa));
        assertEquals(1, merged.size());
        assertEquals("GHSA-xxxx-yyyy-zzzz", merged.get(0).id);
        assertEquals(UnifiedVuln.Source.GITHUB, merged.get(0).source);
    }

    @Test
    void realRepoDataFilesParseCleanly() throws IOException {
        File cnaFile = new File("../../_data/cna-advisories.yaml");
        if (cnaFile.exists()) {
            List<UnifiedVuln> cna = CnaAdvisories.read(cnaFile).toUnifiedVulns();
            assertTrue(cna.size() >= 12, "Expected at least 12 CNA advisories, found " + cna.size());
        }
        File overridesFile = new File("../../_data/cve-overrides.yaml");
        if (overridesFile.exists()) {
            CveOverrides ov = CveOverrides.read(overridesFile);
            assertTrue(ov.toUnifiedVulns().size() >= 23, "Expected at least 23 range overrides");
            assertTrue(ov.notAffectedIds().size() >= 5, "Expected at least 5 notAffected suppressions");
        }
    }
}
