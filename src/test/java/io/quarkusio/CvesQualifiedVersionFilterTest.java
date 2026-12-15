package io.quarkusio;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * How the version filter on {@code /cves/} should order qualified versions such as {@code 3.0.0.Final} and
 * {@code 3.0.0.CR1}, which is what Maven's {@code ComparableVersion} (and so {@code ReleaseIndex}) does.
 * <p>
 * The comparator in {@code cve-list.js} gets two of these wrong, so these tests are disabled until it is fixed.
 * They were run with the class enabled against the current script: five of the nine cases fail (the ones marked
 * as failing below) and the other four pass, so each failure comes from one of the two bugs and not from the test.
 * <ul>
 * <li><b>Release qualifier against a bare version.</b> {@code 3.0.0.Final} sorts after {@code 3.0.0}, but Maven
 * treats them as equal. So {@code <=3.0.0} hides 3.0.0.Final and {@code >3.0.0} shows it.</li>
 * <li><b>Pre-release against a shorter version.</b> {@code 3.0.0.CR1} compares as equal to {@code 3.0}, because the
 * comparison stops at the first missing part when the other side is a zero. A release candidate should sort before
 * the release, so {@code <3.0} should show it and {@code >=3.0} should not.</li>
 * </ul>
 * The data is separate from {@link CvesVersionFilterTest} so that class can keep its expectations free of these
 * versions. When the comparator is fixed, remove {@code @Disabled}, and consider folding these cases into that class.
 */
@Disabled("cve-list.js compares 3.0.0.Final with 3.0.0, and 3.0.0.CR1 with 3.0, differently from Maven")
@QuarkusTest
@TestProfile(CvesQualifiedVersionFilterTest.Profile.class)
public class CvesQualifiedVersionFilterTest extends BrowserTest {

    /** In the order the page lists them: one advisory, and so one row, per release. */
    static final List<String> VERSIONS = List.of("3.0.0.CR1", "3.0.0", "3.0.0.Final", "3.0.1");

    /** Fixture advisories, one per release, as in {@link CvesVersionFilterTest.Profile}; the guides are left out. */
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

        @Produces
        @Singleton
        @Alternative
        @Priority(1)
        CnaAdvisories cnaAdvisories() {
            return new CnaAdvisories(Map.of());
        }
    }

    static Stream<Arguments> releaseQualifierAgainstBareVersion() {
        return Stream.of(
            // fail: 3.0.0.Final is shown by ">3.0.0", hidden by "<=3.0.0", and 3.0.0 is shown by "<3.0.0.Final"
            Arguments.of("<=3.0.0", List.of("3.0.0.CR1", "3.0.0", "3.0.0.Final")),
            Arguments.of(">3.0.0", List.of("3.0.1")),
            Arguments.of("<3.0.0.Final", List.of("3.0.0.CR1")),
            // pass today, kept so the fix does not trade one bug for another
            Arguments.of(">=3.0.0", List.of("3.0.0", "3.0.0.Final", "3.0.1")),
            Arguments.of("<3.0.0", List.of("3.0.0.CR1"))
        );
    }

    static Stream<Arguments> preReleaseAgainstShorterVersion() {
        return Stream.of(
            // fail: 3.0.0.CR1 is treated as equal to 3.0
            Arguments.of("<3.0", List.of("3.0.0.CR1")),
            Arguments.of(">=3.0", List.of("3.0.0", "3.0.0.Final", "3.0.1")),
            // pass today
            Arguments.of("<=3.0", List.of("3.0.0.CR1", "3.0.0", "3.0.0.Final")),
            Arguments.of(">3.0", List.of("3.0.1"))
        );
    }

    @ParameterizedTest(name = "[{index}] \"{0}\"")
    @MethodSource("releaseQualifierAgainstBareVersion")
    void aReleaseQualifierDoesNotChangeTheVersion(String expression, List<String> expected) {
        assertEquals(expected, shownFor(expression), "versions shown for filter \"" + expression + "\"");
    }

    @ParameterizedTest(name = "[{index}] \"{0}\"")
    @MethodSource("preReleaseAgainstShorterVersion")
    void aReleaseCandidateComesBeforeTheReleaseItPrecedes(String expression, List<String> expected) {
        assertEquals(expected, shownFor(expression), "versions shown for filter \"" + expression + "\"");
    }

    private List<String> shownFor(String expression) {
        page.navigate(baseUrl + "/cves/");
        page.locator("#cve-filter-menu summary").click();
        page.locator("#cve-version-filter").fill(expression);

        Locator rows = page.locator(".cves-table tbody tr.cve-row:not(.cve-hidden)");
        List<String> shown = new ArrayList<>();
        for (int i = 0; i < rows.count(); i++) {
            shown.add(rows.nth(i).getAttribute("data-releases").trim());
        }
        // the fixture dates are all equal, so the page order is arbitrary: report in fixture order
        List<String> inFixtureOrder = VERSIONS.stream().filter(v -> shown.contains(v.toLowerCase())).toList();
        assertEquals(shown.size(), inFixtureOrder.size(), "unexpected rows shown: " + shown);
        return inFixtureOrder;
    }
}
