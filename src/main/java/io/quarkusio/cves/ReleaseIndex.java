package io.quarkusio.cves;

import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.maven.artifact.versioning.ComparableVersion;

import io.quarkusio.cves.CveList.AffectedStream;
import io.quarkusio.cves.CveList.ComponentDetail;
import io.quarkusio.cves.CveList.MaintainedBranchImpact;
import io.quarkusio.cves.CveList.ReleaseRange;
import io.quarkusio.cves.CveList.VersionOption;
import io.quarkusio.releases.Micro;
import io.quarkusio.releases.Release;
import io.quarkusio.releases.Releases;

/**
 * Release-lineage index used by {@link CveList} to expand compact {@code affectedReleases.tree}
 * pieces, evaluate CNA component version ranges, and compute maintained-vs-EOL stream impact.
 */
final class ReleaseIndex {

    static final Comparator<String> VERSION_COMPARATOR = Comparator.comparing(
            v -> new ComparableVersion(v == null ? "" : v));

    private final boolean hasMetadata;
    private final List<Release> allReleased;
    private final List<Release> maintainedReleases;
    private final Set<String> maintainedMinors;
    private final Set<String> ltsMinors;
    private final Map<String, String> minorByVersion;
    private final Map<String, String> parentByVersion;
    private final Map<String, List<String>> childrenByVersion;
    private final Map<String, List<String>> scannedChildrenByVersion;
    private final Set<String> scannedVersions;
    private final Map<String, LocalDate> dateByVersion;

    record EvaluatedReleases(List<String> affected, List<ReleaseRange> ranges) {
    }

    record ImpactSummary(
            List<MaintainedBranchImpact> maintainedImpacts,
            List<ReleaseRange> unmaintainedRanges,
            List<String> eolUnfixedRoots,
            List<String> affectedMinors,
            List<AffectedStream> affectedStreams,
            int unfixedMaintainedStreamCount,
            int patchedMaintainedStreamCount,
            int eolStreamCount,
            int preDisclosureCount,
            int postDisclosureCount,
            boolean fixedByDisclosure) {
    }

    private ReleaseIndex(
            boolean hasMetadata,
            List<Release> allReleased,
            List<Release> maintainedReleases,
            Set<String> maintainedMinors,
            Set<String> ltsMinors,
            Map<String, String> minorByVersion,
            Map<String, String> parentByVersion,
            Map<String, List<String>> childrenByVersion,
            Map<String, List<String>> scannedChildrenByVersion,
            Set<String> scannedVersions,
            Map<String, LocalDate> dateByVersion) {
        this.hasMetadata = hasMetadata;
        this.allReleased = allReleased;
        this.maintainedReleases = maintainedReleases;
        this.maintainedMinors = maintainedMinors;
        this.ltsMinors = ltsMinors;
        this.minorByVersion = minorByVersion;
        this.parentByVersion = parentByVersion;
        this.childrenByVersion = childrenByVersion;
        this.scannedChildrenByVersion = scannedChildrenByVersion;
        this.scannedVersions = scannedVersions;
        this.dateByVersion = dateByVersion;
    }

    static ReleaseIndex from(Releases releases, Cves cves, LocalDate today) {
        if (releases == null || releases.releases() == null || releases.releases().isEmpty()) {
            return new ReleaseIndex(false, List.of(), List.of(), Set.of(), Set.of(), Map.of(), Map.of(), Map.of(),
                    Map.of(), Set.of(), Map.of());
        }
        List<Release> allReleased = new ArrayList<>();
        List<Release> maintained = new ArrayList<>();
        Set<String> maintainedMinors = new HashSet<>();
        Set<String> ltsMinors = new HashSet<>();
        Map<String, String> minorByVersion = new HashMap<>();
        Map<String, String> parentByVersion = new HashMap<>();
        Map<String, List<String>> childrenByVersion = new HashMap<>();
        Map<String, LocalDate> dateByVersion = new HashMap<>();

        for (Release r : releases.all()) {
            if (r.upcoming() || r.micros() == null || r.micros().isEmpty()) {
                continue;
            }
            allReleased.add(r);
            if (r.lts()) {
                ltsMinors.add(r.version());
            }
            if (r.communityActive(today)) {
                maintained.add(r);
                maintainedMinors.add(r.version());
            }
            for (Micro m : r.micros()) {
                if (m.version() == null) {
                    continue;
                }
                minorByVersion.put(m.version(), r.version());
                if (m.releaseDate() != null) {
                    dateByVersion.put(m.version(), m.releaseDate());
                }
                if (m.parentRelease() != null) {
                    parentByVersion.put(m.version(), m.parentRelease());
                    childrenByVersion.computeIfAbsent(m.parentRelease(), k -> new ArrayList<>()).add(m.version());
                }
            }
        }

        Set<String> scanned = new HashSet<>();
        if (cves != null && cves.releases() != null) {
            for (Cves.Scanned sr : cves.releases()) {
                if (sr != null && sr.version() != null && !sr.version().isBlank()) {
                    scanned.add(sr.version());
                }
            }
        }
        Map<String, List<String>> scannedChildrenByVersion;
        if (scanned.isEmpty()) {
            scannedChildrenByVersion = childrenByVersion;
        } else {
            scannedChildrenByVersion = new HashMap<>();
            for (String v : scanned) {
                String p = parentByVersion.get(v);
                Set<String> seen = new HashSet<>();
                while (p != null && !scanned.contains(p) && seen.add(p)) {
                    p = parentByVersion.get(p);
                }
                if (p != null && scanned.contains(p)) {
                    scannedChildrenByVersion.computeIfAbsent(p, k -> new ArrayList<>()).add(v);
                }
            }
        }

        return new ReleaseIndex(true, List.copyOf(allReleased), List.copyOf(maintained),
                Set.copyOf(maintainedMinors),
                Set.copyOf(ltsMinors), minorByVersion, parentByVersion, childrenByVersion,
                scannedChildrenByVersion, Set.copyOf(scanned), dateByVersion);
    }

    /**
     * Expands compact {@code affectedReleases.tree} pieces (root + cuts) into the full
     * chronologically sorted list of affected releases using the scanned release lineage.
     */
    List<String> expandTree(List<ReleaseRange> pieces) {
        if (pieces == null || pieces.isEmpty()) {
            return List.of();
        }
        Set<String> affected = new HashSet<>();
        for (ReleaseRange piece : pieces) {
            if (piece == null || piece.root() == null || piece.root().isBlank()) {
                continue;
            }
            Set<String> cuts = piece.cuts() != null ? Set.copyOf(piece.cuts()) : Set.of();
            ArrayDeque<String> queue = new ArrayDeque<>();
            Set<String> visited = new HashSet<>();
            if (!cuts.contains(piece.root()) && visited.add(piece.root())) {
                queue.add(piece.root());
            }
            while (!queue.isEmpty()) {
                String curr = queue.poll();
                affected.add(curr);
                for (String child : scannedChildrenByVersion.getOrDefault(curr, List.of())) {
                    if (!cuts.contains(child) && visited.add(child)) {
                        queue.add(child);
                    }
                }
            }
        }
        if (affected.isEmpty()) {
            return List.of();
        }
        Comparator<String> chrono = Comparator
                .comparing((String v) -> dateByVersion.getOrDefault(v, LocalDate.MIN))
                .thenComparing(VERSION_COMPARATOR);
        return affected.stream().sorted(chrono).toList();
    }

    List<VersionOption> versionOptions() {
        if (!hasMetadata) {
            return List.of();
        }
        List<VersionOption> options = new ArrayList<>();
        for (Release r : allReleased) {
            boolean active = maintainedMinors.contains(r.version());
            String label = r.version() + (r.lts() ? " LTS" : "") + (active ? " (maintained)" : " (EOL)");
            options.add(new VersionOption(r.version(), label));
        }
        for (Release r : allReleased) {
            boolean active = maintainedMinors.contains(r.version());
            for (Micro m : r.micros()) {
                if (m.version() != null) {
                    String label = m.version() + (active ? " (maintained)" : "");
                    options.add(new VersionOption(m.version(), label));
                }
            }
        }
        return List.copyOf(options);
    }

    EvaluatedReleases evaluateCoreComponents(List<ComponentDetail> components) {
        if (!hasMetadata || components == null || components.isEmpty()) {
            return new EvaluatedReleases(List.of(), List.of());
        }
        List<String> ranges = components.stream()
                .filter(c -> c.core() && c.range() != null && !c.range().isBlank())
                .map(ComponentDetail::range)
                .toList();
        if (ranges.isEmpty()) {
            return new EvaluatedReleases(List.of(), List.of());
        }
        Set<String> affectedSet = new HashSet<>();
        for (String ver : minorByVersion.keySet()) {
            for (String expr : ranges) {
                if (matchesRangeExpr(ver, expr)) {
                    affectedSet.add(ver);
                    break;
                }
            }
        }
        if (affectedSet.isEmpty()) {
            return new EvaluatedReleases(List.of(), List.of());
        }
        Comparator<String> chrono = Comparator
                .comparing((String v) -> dateByVersion.getOrDefault(v, LocalDate.MIN))
                .thenComparing(VERSION_COMPARATOR);
        List<String> affectedList = affectedSet.stream().sorted(chrono).toList();

        List<String> roots = new ArrayList<>();
        for (String v : affectedSet) {
            String p = parentByVersion.get(v);
            if (p == null || !affectedSet.contains(p)) {
                roots.add(v);
            }
        }
        roots.sort(chrono);
        List<ReleaseRange> pieces = new ArrayList<>();
        for (String root : roots) {
            List<String> cuts = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            List<String> stack = new ArrayList<>();
            stack.add(root);
            while (!stack.isEmpty()) {
                String cur = stack.remove(stack.size() - 1);
                if (!seen.add(cur)) {
                    continue;
                }
                for (String child : childrenByVersion.getOrDefault(cur, List.of())) {
                    if (affectedSet.contains(child)) {
                        stack.add(child);
                    } else {
                        cuts.add(child);
                    }
                }
            }
            cuts.sort(chrono);
            pieces.add(new ReleaseRange(root, List.copyOf(cuts)));
        }
        return new EvaluatedReleases(affectedList, List.copyOf(pieces));
    }

    ImpactSummary summarize(List<String> affectedList, List<ReleaseRange> rawRanges, LocalDate publishedDate) {
        Map<String, List<String>> releasesByStream = new LinkedHashMap<>();
        for (String ver : affectedList) {
            String minor = minorByVersion.getOrDefault(ver, minorOfVersion(ver));
            if (!minor.isEmpty()) {
                releasesByStream.computeIfAbsent(minor, k -> new ArrayList<>()).add(ver);
            }
        }
        Set<String> affectedMinorsSet = releasesByStream.keySet();
        List<AffectedStream> affectedStreams = releasesByStream.entrySet().stream()
                .sorted(Map.Entry.<String, List<String>>comparingByKey(VERSION_COMPARATOR).reversed())
                .map(e -> {
                    List<String> vers = e.getValue().stream()
                            .sorted(VERSION_COMPARATOR)
                            .toList();
                    return new AffectedStream(
                            e.getKey(),
                            ltsMinors.contains(e.getKey()),
                            maintainedMinors.contains(e.getKey()),
                            vers);
                })
                .toList();

        if (!hasMetadata) {
            return new ImpactSummary(List.of(), List.copyOf(rawRanges), List.of(),
                    List.copyOf(affectedMinorsSet), affectedStreams, 0, 0, affectedMinorsSet.size(), 0, 0, false);
        }
        Set<String> affectedSet = new HashSet<>(affectedList);
        Set<String> allCuts = new LinkedHashSet<>();
        for (ReleaseRange rr : rawRanges) {
            allCuts.addAll(rr.cuts());
        }

        int preCount = 0;
        int postCount = 0;
        for (String ver : affectedList) {
            if (publishedDate != null) {
                LocalDate relDate = dateByVersion.get(ver);
                if (relDate != null && relDate.isBefore(publishedDate)) {
                    preCount++;
                } else {
                    postCount++;
                }
            }
        }
        boolean fixedByDisclosure = publishedDate != null && preCount > 0 && postCount == 0 && !allCuts.isEmpty();

        List<MaintainedBranchImpact> maintainedImpacts = new ArrayList<>();
        int unfixedMaintainedStreams = 0;
        int patchedMaintainedStreams = 0;
        for (Release r : maintainedReleases) {
            List<String> affectedOnBranch = new ArrayList<>();
            for (int i = r.micros().size() - 1; i >= 0; i--) {
                String ver = r.micros().get(i).version();
                if (affectedSet.contains(ver)) {
                    affectedOnBranch.add(ver);
                }
            }
            if (affectedOnBranch.isEmpty()) {
                continue;
            }
            List<String> branchFixes = allCuts.stream()
                    .filter(c -> r.version().equals(minorByVersion.get(c)))
                    .sorted(VERSION_COMPARATOR)
                    .toList();
            String tipVersion = null;
            if (!scannedVersions.isEmpty()) {
                for (Micro m : r.micros()) {
                    if (m.version() != null && !m.preRelease() && scannedVersions.contains(m.version())) {
                        tipVersion = m.version();
                        break;
                    }
                }
                if (tipVersion == null) {
                    for (Micro m : r.micros()) {
                        if (m.version() != null && scannedVersions.contains(m.version())) {
                            tipVersion = m.version();
                            break;
                        }
                    }
                }
            }
            if (tipVersion == null) {
                Micro latestFinal = r.latestMicro();
                tipVersion = latestFinal != null ? latestFinal.version() : r.micros().get(0).version();
            }
            boolean stillAffected = affectedSet.contains(tipVersion);
            if (stillAffected) {
                unfixedMaintainedStreams++;
            } else {
                patchedMaintainedStreams++;
            }
            maintainedImpacts.add(new MaintainedBranchImpact(
                    r.version(),
                    r.lts(),
                    affectedOnBranch.get(0),
                    branchFixes,
                    stillAffected));
        }

        int eolStreamCount = (int) affectedMinorsSet.stream()
                .filter(minor -> !maintainedMinors.contains(minor))
                .count();

        List<ReleaseRange> bounded = new ArrayList<>();
        List<ReleaseRange> activeUnfixed = new ArrayList<>();
        List<ReleaseRange> eolDeadEnds = new ArrayList<>();

        for (ReleaseRange rr : rawRanges) {
            boolean touchesUnmaintained = pieceTouchesUnmaintained(rr, affectedSet);
            if (!touchesUnmaintained) {
                continue;
            }
            if (!rr.cuts().isEmpty()) {
                List<String> sortedCuts = rr.cuts().stream()
                        .sorted(VERSION_COMPARATOR)
                        .toList();
                bounded.add(new ReleaseRange(rr.root(), sortedCuts));
            } else if (pieceTouchesMaintained(rr, affectedSet)) {
                activeUnfixed.add(rr);
            } else {
                eolDeadEnds.add(rr);
            }
        }

        Map<String, Integer> boundedIndexByParent = new HashMap<>();
        for (int i = 0; i < bounded.size(); i++) {
            String p = parentByVersion.get(bounded.get(i).root());
            if (p != null) {
                boundedIndexByParent.putIfAbsent(p, i);
            }
        }

        List<String> standaloneEolRoots = new ArrayList<>();
        for (ReleaseRange eol : eolDeadEnds) {
            String p = parentByVersion.get(eol.root());
            Integer targetIdx = p != null ? boundedIndexByParent.get(p) : null;
            if (targetIdx != null) {
                ReleaseRange cur = bounded.get(targetIdx);
                if (compareVersions(eol.root(), cur.root()) < 0) {
                    bounded.set(targetIdx, new ReleaseRange(eol.root(), cur.cuts()));
                }
            } else {
                standaloneEolRoots.add(eol.root());
            }
        }

        List<ReleaseRange> unmaintainedRanges = new ArrayList<>(bounded.size() + activeUnfixed.size());
        unmaintainedRanges.addAll(bounded);
        unmaintainedRanges.addAll(activeUnfixed);
        unmaintainedRanges.sort(Comparator.comparing(ReleaseRange::root, VERSION_COMPARATOR));

        standaloneEolRoots.sort(VERSION_COMPARATOR);

        return new ImpactSummary(
                List.copyOf(maintainedImpacts),
                List.copyOf(unmaintainedRanges),
                List.copyOf(standaloneEolRoots),
                List.copyOf(affectedMinorsSet),
                affectedStreams,
                unfixedMaintainedStreams,
                patchedMaintainedStreams,
                eolStreamCount,
                preCount,
                postCount,
                fixedByDisclosure);
    }

    private boolean pieceTouchesMaintained(ReleaseRange rr, Set<String> affectedSet) {
        return pieceTouches(rr, affectedSet, true);
    }

    private boolean pieceTouchesUnmaintained(ReleaseRange rr, Set<String> affectedSet) {
        return pieceTouches(rr, affectedSet, false);
    }

    private boolean pieceTouches(ReleaseRange rr, Set<String> affectedSet, boolean wantMaintained) {
        Set<String> cuts = new HashSet<>(rr.cuts());
        Set<String> visited = new HashSet<>();
        List<String> stack = new ArrayList<>();
        stack.add(rr.root());
        while (!stack.isEmpty()) {
            String v = stack.remove(stack.size() - 1);
            if (cuts.contains(v) || !visited.add(v)) {
                continue;
            }
            if (affectedSet.contains(v)) {
                String minor = minorByVersion.get(v);
                boolean isMaint = minor != null && maintainedMinors.contains(minor);
                if (isMaint == wantMaintained) {
                    return true;
                }
            }
            for (String child : childrenByVersion.getOrDefault(v, List.of())) {
                if (!cuts.contains(child)) {
                    stack.add(child);
                }
            }
        }
        return false;
    }

    static int compareVersions(String a, String b) {
        return VERSION_COMPARATOR.compare(a, b);
    }

    static boolean matchesRangeExpr(String version, String expr) {
        boolean matchedAnyClause = false;
        for (String part : expr.split(",")) {
            String p = part.trim();
            if (p.isEmpty()) {
                continue;
            }
            matchedAnyClause = true;
            if (p.startsWith(">=")) {
                if (compareVersions(version, p.substring(2).trim()) < 0)
                    return false;
            } else if (p.startsWith(">")) {
                if (compareVersions(version, p.substring(1).trim()) <= 0)
                    return false;
            } else if (p.startsWith("<=")) {
                if (compareVersions(version, p.substring(2).trim()) > 0)
                    return false;
            } else if (p.startsWith("<")) {
                if (compareVersions(version, p.substring(1).trim()) >= 0)
                    return false;
            } else if (p.startsWith("=")) {
                if (compareVersions(version, p.substring(1).trim()) != 0)
                    return false;
            } else {
                return false;
            }
        }
        return matchedAnyClause;
    }

    static String minorOfVersion(String version) {
        if (version == null) {
            return "";
        }
        String[] parts = version.split("\\.");
        return parts.length >= 2 ? parts[0] + "." + parts[1] : "";
    }

    static boolean isQuarkusCoordinate(String component) {
        if (component == null) {
            return false;
        }
        String lower = component.toLowerCase(Locale.ROOT);
        return lower.startsWith("io.quarkus:")
                || lower.startsWith("io.quarkus.")
                || lower.startsWith("io.quarkiverse.");
    }
}
