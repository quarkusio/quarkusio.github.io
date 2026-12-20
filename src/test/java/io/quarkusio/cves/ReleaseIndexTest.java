package io.quarkusio.cves;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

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
                    Arguments.of("3.33.0", ">=3.33", true),

                    // A clause that can't be understood, or an empty expression, never matches
                    Arguments.of("3.33.4", "", false),
                    Arguments.of("3.33.4", " , ", false),
                    Arguments.of("3.33.4", "~3.33.0", false),
                    Arguments.of("3.33.4", ">=3.27.0, ~3.33.0", false));
        }

        @ParameterizedTest(name = "{0} in \"{1}\" -> {2}")
        @MethodSource("ranges")
        void matchesRangeExpr(String version, String expr, boolean expected) {
            assertEquals(expected, ReleaseIndex.matchesRangeExpr(version, expr),
                    version + " against \"" + expr + "\"");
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
     * The shorthands the version filter on {@code /cves/} understands, which {@link ReleaseIndex#matchesRangeExpr}
     * does not yet. Today the filter is JavaScript ({@code public/assets/javascript/cve-list.js}); these are the
     * cases to make pass once it moves to Java:
     * <ul>
     * <li>a bare version, such as {@code 3.33.1}, means exactly that release, never a prefix of it;</li>
     * <li>a bare {@code major.minor}, such as {@code 3.33}, means every release in that stream;</li>
     * <li>{@code a..b} means {@code >=a, <=b}, inclusive at both ends;</li>
     * <li>a bare version is matched ignoring case and surrounding whitespace.</li>
     * </ul>
     * The expected values were produced by running the real {@code matchesVersionFilter} from that file under Node,
     * for a release row listing one version and its minor. {@code CvesVersionFilterTest} checks the same behaviour in
     * the browser, against the JavaScript that ships.
     */
    @Nested
    @Disabled("Not yet supported by ReleaseIndex.matchesRangeExpr; enable when the version filter moves to Java")
    class VersionFilterShorthands {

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
        void matchesRangeExpr(String version, String expr, boolean expected) {
            assertEquals(expected, ReleaseIndex.matchesRangeExpr(version, expr),
                    version + " against \"" + expr + "\"");
        }
    }
}
