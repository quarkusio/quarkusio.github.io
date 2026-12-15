package io.quarkusio.cves;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.quarkusio.releases.Releases;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Pins down the version ordering and range matching that decide which releases a CVE is shown as affecting.
 * <p>
 * Each case is a table row of version, range expression and expected result. Both outcomes are covered:
 * a comparison that is too loose (for example {@code <} behaving like {@code <=}, or a
 * string comparison that puts 3.10 before 3.9) must fail here and not only be noticed by eye on the page.
 * The data is hand-written, so the tests do not change when the synced CVE data does.
 * {@link CveListTest}.
 */
class ReleaseIndexTest {

    @Nested
    class RangeMatching {

        static Stream<Arguments> ranges() {
            return Stream.of(
                    // Each operator, below / on / above the boundary
                    Arguments.of("3.33.4", "<3.33.5", true),
                    Arguments.of("3.33.5", "<3.33.5", false),
                    Arguments.of("3.33.6", "<3.33.5", false),
                    Arguments.of("3.33.4", "<=3.33.5", true),
                    Arguments.of("3.33.5", "<=3.33.5", true),
                    Arguments.of("3.33.6", "<=3.33.5", false),
                    Arguments.of("3.33.4", ">3.33.5", false),
                    Arguments.of("3.33.5", ">3.33.5", false),
                    Arguments.of("3.33.6", ">3.33.5", true),
                    Arguments.of("3.33.4", ">=3.33.5", false),
                    Arguments.of("3.33.5", ">=3.33.5", true),
                    Arguments.of("3.33.6", ">=3.33.5", true),
                    Arguments.of("3.33.5", "=3.33.5", true),
                    Arguments.of("3.33.6", "=3.33.5", false),

                    // Compound ranges: lower bound inclusive, upper bound exclusive
                    Arguments.of("3.27.0", ">=3.27.0, <3.33.5", true),
                    Arguments.of("3.26.9", ">=3.27.0, <3.33.5", false),
                    Arguments.of("3.33.4", ">=3.27.0, <3.33.5", true),
                    Arguments.of("3.33.5", ">=3.27.0, <3.33.5", false),
                    Arguments.of("3.33.4", ">=3.27.0,<3.33.5", true), // no space after the comma
                    Arguments.of("3.33.4", "  >=  3.27.0 ,  < 3.33.5  ", true), // whitespace is ignored

                    // Numeric, not lexicographic, ordering: 3.10 is after 3.9, and 3.9.10 is after 3.9.9
                    Arguments.of("3.10.0", ">3.9.0", true),
                    Arguments.of("3.9.0", ">3.10.0", false),
                    Arguments.of("3.10.0", "<3.9.0", false),
                    Arguments.of("3.9.10", ">3.9.9", true),
                    Arguments.of("3.9.9", "<3.9.10", true),
                    Arguments.of("3.10.1", ">=3.9.0, <3.10.2", true),

                    // Qualifiers, using real shapes from the data: Final is the release, CR/Beta/Alpha come before it
                    Arguments.of("3.0.0.Final", ">=3.0.0.CR1", true),
                    Arguments.of("3.0.0.CR1", "<3.0.0.Final", true),
                    Arguments.of("3.0.0.CR1", ">=3.0.0.Final", false),
                    Arguments.of("3.0.0.Alpha1", "<3.0.0.Beta1", true),
                    Arguments.of("3.0.0.Beta1", "<3.0.0.CR1", true),
                    Arguments.of("3.0.0.Final", "=3.0.0", true),
                    Arguments.of("4.1.137.Final", "<4.1.138.Final", true),
                    Arguments.of("4.1.138.Final", "<4.1.138.Final", false),
                    Arguments.of("4.2.0.Alpha1", ">=4.2.0.Alpha1, <4.2.18.Final", true),
                    Arguments.of("4.2.18.Final", ">=4.2.0.Alpha1, <4.2.18.Final", false),
                    Arguments.of("4.1.137.Final", ">=4.2.0.Alpha1, <4.2.18.Final", false),

                    // Missing trailing segments are zeros
                    Arguments.of("3.33", "=3.33.0", true),
                    Arguments.of("3.33.0", ">=3.33", true));
        }

        @ParameterizedTest(name = "{0} in \"{1}\" -> {2}")
        @MethodSource("ranges")
        void matchesRangeExpr(String version, String expr, boolean expected) {
            assertEquals(expected, ReleaseIndex.matchesRangeExpr(version, expr),
                    version + " against \"" + expr + "\"");
        }

        static Stream<Arguments> unreadableRanges() {
            return Stream.of(
                    // expression, the part the message must point at
                    Arguments.of("~3.33.0", "~3.33.0"), // an operator we do not have
                    Arguments.of(">=3.27.0, ~3.33.0", "~3.33.0"), // one bad clause spoils the whole range
                    Arguments.of("3.33.1", "3.33.1"), // a bare version is not a range in the advisory data
                    Arguments.of(">=3.27.0 <3.33.5", ">=3.27.0 <3.33.5"), // a missing comma
                    Arguments.of(">=", ">="), // an operator with no version
                    Arguments.of(">=3.27.0,", ""), // a dangling comma
                    Arguments.of(">=abc", ">=abc"), // not a version
                    Arguments.of(" , ", ""), // nothing but separators
                    Arguments.of("", "Empty"),
                    Arguments.of("   ", "Empty"));
        }

        @ParameterizedTest(name = "\"{0}\" is rejected")
        @MethodSource("unreadableRanges")
        void rejectsRangesItCannotUnderstandInsteadOfMatchingNothing(String expr, String pointsAt) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> ReleaseIndex.matchesRangeExpr("3.33.4", expr));
            assertTrue(e.getMessage().contains(pointsAt),
                    "message should point at \"" + pointsAt + "\" but was: " + e.getMessage());
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {
                // taken from _data/cna-advisories.yaml and _data/cve-overrides.yaml
                ">=3.34.0.CR1, <3.39.5",
                ">=4.0.0.Beta1, <4.0.0.Beta2",
                ">=1.8.0.CR1, <3.27.6.1",
                ">=3.28.0.CR1, <3.33.3.3",
                "<4.1.138.Final",
                ">=4.2.0.Alpha1, <4.2.18.Final",
                ">=2.7.0.Final, <2.9.2.SP1",
                "<2.6.10.SP1" })
        void acceptsTheKindsOfRangeTheDataActuallyUses(String expr) {
            assertDoesNotThrow(() -> ReleaseIndex.matchesRangeExpr("3.0.0", expr));
        }
    }

    @Nested
    class EvaluatingComponentRanges {

        private final LocalDate today = LocalDate.of(2026, 12, 3);

        private ReleaseIndex indexOf(String... versions) {
            List<Releases.MicroEntry> micros = new ArrayList<>();
            String parent = null;
            for (String v : versions) {
                micros.add(new Releases.MicroEntry(v, "2026-04-01", null, "bom", false, false, false, parent));
                parent = v;
            }
            Releases.Entry minor = new Releases.Entry("3.33", "2026-03-25", null, "2027-03-25", true, false, false,
                    null, null, null, null, null, micros);
            return ReleaseIndex.from(new Releases(null, null, List.of(), List.of(minor)), null, today);
        }

        private static CveList.ComponentDetail component(String name, String range, boolean core) {
            return new CveList.ComponentDetail(name, range, core, List.of());
        }

        @Test
        void listsTheReleasesTheRangeCovers() {
            ReleaseIndex index = indexOf("3.33.1", "3.33.2", "3.33.3");
            ReleaseIndex.EvaluatedReleases result = index.evaluateCoreComponents(
                    List.of(component("io.quarkus:quarkus-fixture", ">=3.33.1, <3.33.3", true)));
            assertEquals(List.of("3.33.1", "3.33.2"), result.affected());
        }

        @Test
        void aMistakeInACoreRangeFailsInsteadOfListingNoReleases() {
            ReleaseIndex index = indexOf("3.33.1", "3.33.2");
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> index.evaluateCoreComponents(
                            List.of(component("io.quarkus:quarkus-fixture", ">=3.33.1 <3.33.3", true))));
            assertTrue(e.getMessage().contains(">=3.33.1 <3.33.3"), e.getMessage());
        }

        @Test
        void aMistakeIsReportedEvenWhenThereIsNoReleaseDataToEvaluateItAgainst() {
            ReleaseIndex noReleases = ReleaseIndex.from(null, null, today);
            assertThrows(IllegalArgumentException.class, () -> noReleases.evaluateCoreComponents(
                    List.of(component("io.quarkus:quarkus-fixture", "~3.33.0", true))));
        }

        @Test
        void rangesOfComponentsThatAreNotQuarkusAreNotEvaluated() {
            // Third-party ranges are not used to work out Quarkus releases, so they are not checked here either
            ReleaseIndex index = indexOf("3.33.1");
            ReleaseIndex.EvaluatedReleases result = index.evaluateCoreComponents(
                    List.of(component("io.netty:netty-codec-http", "not a range", false)));
            assertTrue(result.affected().isEmpty());
        }

        @Test
        void aBlankRangeMeansNoRangeWasGivenAndIsNotAnError() {
            ReleaseIndex index = indexOf("3.33.1");
            ReleaseIndex.EvaluatedReleases result = index.evaluateCoreComponents(
                    List.of(component("io.quarkus:quarkus-fixture", null, true),
                            component("io.quarkus:quarkus-other", "  ", true)));
            assertTrue(result.affected().isEmpty());
        }
    }

    @Nested
    class VersionOrdering {

        @Test
        void versionsSortNumericallyOldestFirst() {
            List<String> shuffled = List.of("3.10.0", "3.9.10", "3.0.0.Final", "3.9.2", "3.0.0.CR1", "3.9.9", "3.2.0",
                    "3.0.0.Alpha1");
            List<String> sorted = shuffled.stream().sorted(ReleaseIndex.VERSION_COMPARATOR).toList();
            assertEquals(List.of("3.0.0.Alpha1", "3.0.0.CR1", "3.0.0.Final", "3.2.0", "3.9.2", "3.9.9", "3.9.10",
                    "3.10.0"), sorted);
        }

        @Test
        void comparisonIsAntisymmetricAndConsistentWithRanges() {
            List<String> versions = List.of("3.0.0.Alpha1", "3.0.0.CR1", "3.0.0.Final", "3.9.9", "3.9.10", "3.10.0",
                    "3.33.5");
            for (String a : versions) {
                for (String b : versions) {
                    int ab = Integer.signum(ReleaseIndex.compareVersions(a, b));
                    int ba = Integer.signum(ReleaseIndex.compareVersions(b, a));
                    assertEquals(-ab, ba, "compare(" + a + ", " + b + ") must be the inverse of compare(" + b + ", " + a + ")");
                    // The range operators must agree with the comparator they are built on
                    assertEquals(ab < 0, ReleaseIndex.matchesRangeExpr(a, "<" + b), a + " < " + b);
                    assertEquals(ab <= 0, ReleaseIndex.matchesRangeExpr(a, "<=" + b), a + " <= " + b);
                    assertEquals(ab > 0, ReleaseIndex.matchesRangeExpr(a, ">" + b), a + " > " + b);
                    assertEquals(ab >= 0, ReleaseIndex.matchesRangeExpr(a, ">=" + b), a + " >= " + b);
                    assertEquals(ab == 0, ReleaseIndex.matchesRangeExpr(a, "=" + b), a + " = " + b);
                }
            }
        }
    }

    /**
     * The shorthands the version filter on {@code /cves/} understands. Today the filter is JavaScript
     * ({@code public/assets/javascript/cve-list.js}); these are the cases to make pass once it moves to Java:
     * <ul>
     * <li>a bare version, such as {@code 3.33.1}, means exactly that release, never a prefix of it;</li>
     * <li>a bare {@code major.minor}, such as {@code 3.33}, means every release in that stream;</li>
     * <li>{@code a..b} means {@code >=a, <=b}, inclusive at both ends;</li>
     * <li>a bare version is matched ignoring case and surrounding whitespace.</li>
     * </ul>
     * They belong to a separate method, not to {@link ReleaseIndex#matchesRangeExpr}, which reads the ranges in the
     * advisory data and deliberately rejects anything that is not an operator and a version.
     * <p>
     * The expected values were produced by running the real {@code matchesVersionFilter} from that file under Node,
     * for a release row listing one version and its minor. {@code CvesVersionFilterTest} checks the same behaviour in
     * the browser, against the JavaScript that ships.
     */
    @Nested
    @Disabled("ReleaseIndex.matchesFilter does not exist yet; enable when the version filter moves to Java")
    class VersionFilterShorthands {

        /** The method these cases are for. Replace it with a call to the real one when it exists. */
        private static boolean matchesFilter(String version, String filter) {
            throw new UnsupportedOperationException("ReleaseIndex.matchesFilter has not been written yet");
        }

        static Stream<Arguments> shorthands() {
            return Stream.of(
                    // A bare version is an exact release, never a prefix: 3.33.10 is not 3.33.1
                    Arguments.of("3.33.1", "3.33.1", true),
                    Arguments.of("3.33.2", "3.33.1", false),
                    Arguments.of("3.33.10", "3.33.1", false),

                    // A bare major.minor is a whole stream, and 3.3 is not 3.33
                    Arguments.of("3.33.1", "3.33", true),
                    Arguments.of("3.33.7", "3.33", true),
                    Arguments.of("3.34.0", "3.33", false),
                    Arguments.of("3.3.1", "3.33", false),
                    Arguments.of("3.33.1", "3.3", false),

                    // Exact matches ignore case and surrounding whitespace
                    Arguments.of("3.0.0.Final", "3.0.0.final", true),
                    Arguments.of("3.0.0.Final", "3.0.0.FINAL", true),
                    Arguments.of("3.33.1", " 3.33.1 ", true),

                    // a..b is inclusive at both ends
                    Arguments.of("3.33.0", "3.33.0..3.33.5", true),
                    Arguments.of("3.33.5", "3.33.0..3.33.5", true),
                    Arguments.of("3.33.6", "3.33.0..3.33.5", false),
                    Arguments.of("3.32.9", "3.33.0..3.33.5", false),
                    Arguments.of("3.33.3", "3.33.0 .. 3.33.5", true),
                    Arguments.of("3.33.3", "3.27..3.34", true),

                    // Surprising but real: the upper bound is an exact "<= 3.33", so 3.33.3 is past it.
                    // Decide whether to keep this when porting; if not, change both sides together.
                    Arguments.of("3.33.3", "3.27..3.33", false));
        }

        @ParameterizedTest(name = "{0} in \"{1}\" -> {2}")
        @MethodSource("shorthands")
        void matchesFilter(String version, String filter, boolean expected) {
            assertEquals(expected, matchesFilter(version, filter), version + " against \"" + filter + "\"");
        }
    }
}
