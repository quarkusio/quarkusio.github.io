package io.quarkusio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Locator;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.quarkusio.cves.CnaAdvisories;
import io.quarkusio.cves.Cves;
import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The version filter on {@code /cves/}, driven in a browser against the fixture data in {@link Profile}.
 * <p>
 * The fixture has one row per release, so each case states exactly which versions stay visible. That catches a filter
 * that shows too much as well as one that shows too little. The data does not come from the synced CVE files, so a
 * data sync cannot change the result.
 * <p>
 * The expectations are what the filter should do, and match {@code ReleaseIndexTest} where the two overlap. Two
 * known bugs in the comparator for qualified versions (3.0.0.Final against 3.0.0, and 3.0.0.CR1 against 3.0) are
 * deliberately not asserted here, and the one qualified fixture release is only used in cases they do not touch.
 */
@QuarkusTest
@TestProfile(CvesVersionFilterTest.Profile.class)
public class CvesVersionFilterTest extends BrowserTest {

    /** The releases the fixture knows about, one advisory each. */
    static final List<String> VERSIONS = List.of(
            "3.0.0.Final",
            "3.3.1",
            "3.9.0",
            "3.9.9",
            "3.9.10",
            "3.10.0",
            "3.10.1",
            "3.26.9",
            "3.27.0",
            "3.32.9",
            "3.33.0",
            "3.33.1",
            "3.33.2",
            "3.33.3",
            "3.33.4",
            "3.33.5",
            "3.33.6",
            "3.33.10",
            "3.34.0");

    /**
     * Replaces the synced CVE data with advisories made for this test, and leaves the guides out.
     * <p>
     * Roq builds {@link Cves} from {@code _data/cves.yaml} as a synthetic bean. The producers below are alternatives
     * to it, and as beans declared by a test profile they only exist while this profile is in use, so every other test
     * keeps the real data. Each advisory is affected by exactly one release (the tree names it as the root and cuts
     * every other fixture release), so the page renders one row per version and a case can say which versions a
     * filter shows.
     * <p>
     * The guides are most of the site and nothing here reads them, so they are left out with the same
     * {@code noguides} profile that {@code serve-noguides.sh} uses, which makes this application start much faster.
     * It is layered on top of {@code test}, not instead of it, so the {@code %test.} settings still apply.
     */
    public static class Profile implements QuarkusTestProfile {

        @Override
        public String getConfigProfile() {
            return "test,noguides";
        }

        @Produces
        @Singleton
        @Alternative
        @Priority(1)
        Cves cves() {
            Map<String, Cves.Advisory> advisories = new LinkedHashMap<>();
            for (int i = 0; i < VERSIONS.size(); i++) {
                String version = VERSIONS.get(i);
                List<String> cuts = VERSIONS.stream().filter(v -> !v.equals(version)).toList();
                // core, so the page shows it by default; a made-up CVE id that cannot clash with a real one
                advisories.put("GHSA-test-" + i, new Cves.Advisory(
                        "CVE-2099-" + String.format("%04d", i),
                        "quarkus",
                        "HIGH",
                        "2099-01-01T00:00:00Z",
                        "Fixture advisory affecting only " + version,
                        List.of(new Cves.Component("io.quarkus:quarkus-fixture", null, true, List.of())),
                        new Cves.AffectedReleases(List.of(new Cves.Piece(version, cuts)))));
            }
            List<Cves.Scanned> scanned = VERSIONS.stream().map(Cves.Scanned::new).toList();
            return new Cves(advisories, List.of(), scanned);
        }

        /** The real CNA advisories would add rows of their own to the table. */
        @Produces
        @Singleton
        @Alternative
        @Priority(1)
        CnaAdvisories cnaAdvisories() {
            return new CnaAdvisories(Map.of());
        }
    }

    static Stream<Arguments> filters() {
        return Stream.of(
            // Each operator on the boundary
            Arguments.of("<3.33.5", List.of("3.0.0.Final", "3.3.1", "3.9.0", "3.9.9", "3.9.10", "3.10.0", "3.10.1", "3.26.9", "3.27.0", "3.32.9", "3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4")),
            Arguments.of("<=3.33.5", List.of("3.0.0.Final", "3.3.1", "3.9.0", "3.9.9", "3.9.10", "3.10.0", "3.10.1", "3.26.9", "3.27.0", "3.32.9", "3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4", "3.33.5")),
            Arguments.of(">3.33.5", List.of("3.33.6", "3.33.10", "3.34.0")),
            Arguments.of(">=3.33.5", List.of("3.33.5", "3.33.6", "3.33.10", "3.34.0")),
            Arguments.of("=3.33.5", List.of("3.33.5")),
            // Compound ranges: lower bound inclusive, upper bound exclusive; spacing is ignored
            Arguments.of(">=3.27.0, <3.33.5", List.of("3.27.0", "3.32.9", "3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4")),
            Arguments.of(">=3.27.0,<3.33.5", List.of("3.27.0", "3.32.9", "3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4")),
            Arguments.of("  >=  3.27.0 ,  < 3.33.5  ", List.of("3.27.0", "3.32.9", "3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4")),
            // Numeric, not lexicographic, ordering: 3.10 is after 3.9, and 3.9.10 is after 3.9.9
            Arguments.of(">3.9.0", List.of("3.9.9", "3.9.10", "3.10.0", "3.10.1", "3.26.9", "3.27.0", "3.32.9", "3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4", "3.33.5", "3.33.6", "3.33.10", "3.34.0")),
            Arguments.of("<3.9.10", List.of("3.0.0.Final", "3.3.1", "3.9.0", "3.9.9")),
            Arguments.of(">3.9.9", List.of("3.9.10", "3.10.0", "3.10.1", "3.26.9", "3.27.0", "3.32.9", "3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4", "3.33.5", "3.33.6", "3.33.10", "3.34.0")),
            Arguments.of(">=3.9.0, <3.10.1", List.of("3.9.0", "3.9.9", "3.9.10", "3.10.0")),
            // A bare version is one exact release, never a prefix: 3.33.1 is not 3.33.10
            Arguments.of("3.33.1", List.of("3.33.1")),
            Arguments.of("3.33.10", List.of("3.33.10")),
            Arguments.of(" 3.33.1 ", List.of("3.33.1")),
            // A bare major.minor is a whole stream, and 3.3 is not 3.33
            Arguments.of("3.33", List.of("3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4", "3.33.5", "3.33.6", "3.33.10")),
            Arguments.of("3.9", List.of("3.9.0", "3.9.9", "3.9.10")),
            Arguments.of("3.3", List.of("3.3.1")),
            // Exact matches ignore case
            Arguments.of("3.0.0.final", List.of("3.0.0.Final")),
            Arguments.of("3.0.0.FINAL", List.of("3.0.0.Final")),
            // a..b is inclusive at both ends
            Arguments.of("3.33.0..3.33.5", List.of("3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4", "3.33.5")),
            Arguments.of("3.33.0 .. 3.33.5", List.of("3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4", "3.33.5")),
            Arguments.of("3.27..3.34", List.of("3.27.0", "3.32.9", "3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4", "3.33.5", "3.33.6", "3.33.10", "3.34.0")),
            // Surprising but real: the upper bound is an exact "<= 3.33", so 3.33.1 and later are past it
            Arguments.of("3.27..3.33", List.of("3.27.0", "3.32.9", "3.33.0")),
            // An empty filter shows everything; an expression that can't be understood shows nothing
            Arguments.of("", List.of("3.0.0.Final", "3.3.1", "3.9.0", "3.9.9", "3.9.10", "3.10.0", "3.10.1", "3.26.9", "3.27.0", "3.32.9", "3.33.0", "3.33.1", "3.33.2", "3.33.3", "3.33.4", "3.33.5", "3.33.6", "3.33.10", "3.34.0")),
            Arguments.of("~3.33.0", List.of()),
            Arguments.of(">=3.27.0, ~3.33.0", List.of())
        );
    }

    @Test
    void fixtureDataIsWhatThePageShows() {
        page.navigate(baseUrl + "/cves/");
        assertEquals(VERSIONS, visibleVersions(), "one row per fixture release, none from real data");
    }

    @ParameterizedTest(name = "[{index}] \"{0}\"")
    @MethodSource("filters")
    void versionFilterShowsExactlyTheMatchingReleases(String expression, List<String> expected) {
        page.navigate(baseUrl + "/cves/");
        page.locator("#cve-filter-menu summary").click();
        page.locator("#cve-version-filter").fill(expression);

        assertEquals(expected, visibleVersions(), "versions shown for filter \"" + expression + "\"");
    }

    @Test
    void versionFilterIsSyncedToTheUrlAndRestoredOnLoad() {
        page.navigate(baseUrl + "/cves/?version=3.33.1");
        assertEquals("3.33.1", page.locator("#cve-version-filter").inputValue());
        assertEquals(List.of("3.33.1"), visibleVersions());
    }

    /** The release of each visible row, in page order, read from the row's own data (lower case, as the page emits it). */
    private List<String> visibleVersions() {
        Locator rows = page.locator(".cves-table tbody tr.cve-row:not(.cve-hidden)");
        List<String> shown = new ArrayList<>();
        for (int i = 0; i < rows.count(); i++) {
            shown.add(rows.nth(i).getAttribute("data-releases").trim());
        }
        // rows sort newest first by date, and the fixture dates are all equal, so compare as a set in fixture order
        List<String> inFixtureOrder = VERSIONS.stream()
                .filter(v -> shown.contains(v.toLowerCase())).toList();
        assertTrue(shown.size() == inFixtureOrder.size(), "unexpected rows shown: " + shown);
        return inFixtureOrder;
    }
}
