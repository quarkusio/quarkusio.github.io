package io.quarkusio.cves;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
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
import java.util.Optional;
import java.util.Set;

import io.quarkusio.releases.Micro;
import io.quarkusio.releases.Release;
import io.quarkusio.releases.Releases;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * View model for {@code /cves/all/}: every evaluated advisory and pending CVE
 * from {@code _data/cves.yaml},
 * sorted newest-first by publication date, with stable lowercase anchor ids for
 * both CVE and GHSA ids,
 * maintained-vs-EOL release breakdown, collapsed EOL ranges, and version filter
 * options.
 */
@ApplicationScoped
@Named("cveList")
public class CveList {

    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private final List<Entry> entries;
    private final List<DetailView> detailViews;
    private final Map<String, DetailView> detailByAnchor;
    private final List<VersionOption> versionOptions;
    private final int advisoryCount;
    private final int pendingCount;
    private final int coreCount;
    private final int defaultVisibleCount;

    @Inject
    public CveList(Cves cves, Releases releases, CnaAdvisories cnaAdvisories) {
        this(cves, releases, cnaAdvisories, LocalDate.now());
    }

    CveList(Cves cves) {
        this(cves, null, null, LocalDate.now());
    }

    CveList(Cves cves, Releases releases, LocalDate today) {
        this(cves, releases, null, today);
    }

    CveList(Cves cves, Releases releases, CnaAdvisories cnaAdvisories, LocalDate today) {
        ReleaseIndex relIndex = ReleaseIndex.from(releases, cves, today);
        Map<String, CnaAdvisories.Entry> cnaByCve = normalizeCna(cnaAdvisories);
        List<Entry> built = build(cves, relIndex, cnaByCve);
        this.entries = built;
        this.versionOptions = relIndex.versionOptions();

        Map<String, DetailView> detailMap = new LinkedHashMap<>();
        for (Entry e : built) {
            if (!e.hasDetailPage()) {
                continue;
            }
            CnaAdvisories.Entry cna = cnaByCve.get(e.anchorId());
            if (cna == null && e.cveId() != null) {
                cna = cnaByCve.get(e.cveId().toLowerCase(Locale.ROOT));
            }
            if (cna != null) {
                DetailView dv = DetailView.of(e, cna);
                detailMap.put(e.anchorId(), dv);
            }
        }
        this.detailByAnchor = Map.copyOf(detailMap);
        this.detailViews = List.copyOf(detailMap.values());

        int adv = 0;
        int pend = 0;
        int core = 0;
        int defVis = 0;
        for (Entry e : built) {
            if (e.pending()) {
                pend++;
            } else {
                adv++;
            }
            if (e.core()) {
                core++;
            }
            if (e.core() && !e.pending()) {
                defVis++;
            }
        }
        this.advisoryCount = adv;
        this.pendingCount = pend;
        this.coreCount = core;
        this.defaultVisibleCount = defVis;
    }

    public List<Entry> entries() {
        return entries;
    }

    public List<DetailView> detailViews() {
        return detailViews;
    }

    public Optional<DetailView> detailByAnchor(String anchorId) {
        if (anchorId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(detailByAnchor.get(anchorId.trim().toLowerCase(Locale.ROOT)));
    }

    public List<VersionOption> versionOptions() {
        return versionOptions;
    }

    public int totalCount() {
        return entries.size();
    }

    public int advisoryCount() {
        return advisoryCount;
    }

    public int pendingCount() {
        return pendingCount;
    }

    public int coreCount() {
        return coreCount;
    }

    public int defaultVisibleCount() {
        return defaultVisibleCount;
    }

    static List<Entry> build(Cves cves) {
        return build(cves, ReleaseIndex.from(null, cves, LocalDate.now()), Map.of());
    }

    static List<Entry> build(Cves cves, Releases releases, LocalDate today) {
        return build(cves, ReleaseIndex.from(releases, cves, today), Map.of());
    }

    private static Map<String, CnaAdvisories.Entry> normalizeCna(CnaAdvisories cnaAdvisories) {
        if (cnaAdvisories == null || cnaAdvisories.advisories() == null || cnaAdvisories.advisories().isEmpty()) {
            return Map.of();
        }
        Map<String, CnaAdvisories.Entry> out = new LinkedHashMap<>();
        for (Map.Entry<String, CnaAdvisories.Entry> e : cnaAdvisories.advisories().entrySet()) {
            if (e.getKey() == null || e.getKey().isBlank() || e.getValue() == null) {
                continue;
            }
            out.put(e.getKey().trim().toLowerCase(Locale.ROOT), e.getValue());
        }
        return out;
    }

    private static List<Entry> build(Cves cves, ReleaseIndex relIndex, Map<String, CnaAdvisories.Entry> cnaByAnchor) {
        List<Entry> out = new ArrayList<>();
        Set<String> seenAnchors = new HashSet<>();

        if (cves != null && cves.advisories() != null) {
            for (Map.Entry<String, Cves.Advisory> e : cves.advisories().entrySet()) {
                String keyId = e.getKey();
                Cves.Advisory a = e.getValue();
                if (a == null) {
                    continue;
                }
                String cveId = blankToNull(a.cve());
                String ghsaId = keyId != null && keyId.startsWith("GHSA-") ? keyId : null;
                String primaryId = cveId != null ? cveId : keyId;
                String anchorId = primaryId.toLowerCase(Locale.ROOT);
                String secondaryAnchorId = cveId != null && ghsaId != null && !cveId.equalsIgnoreCase(ghsaId)
                        ? ghsaId.toLowerCase(Locale.ROOT)
                        : null;
                seenAnchors.add(anchorId);

                CnaAdvisories.Entry cna = cnaByAnchor.get(anchorId);
                boolean hasDetailPage = cna != null;
                String source = blankToNull(a.source());
                if (source == null && hasDetailPage && ghsaId == null) {
                    source = "quarkus";
                }

                List<ComponentDetail> components = new ArrayList<>();
                boolean core = "quarkus".equalsIgnoreCase(source) || hasDetailPage;
                if (a.affectedComponents() != null) {
                    for (Cves.Component c : a.affectedComponents()) {
                        if (c == null || c.component() == null) {
                            continue;
                        }
                        boolean isCore = Boolean.TRUE.equals(c.core()) || isQuarkusCoordinate(c.component());
                        if (isCore) {
                            core = true;
                        }
                        List<String> shipped = c.shipped() != null ? List.copyOf(c.shipped()) : List.of();
                        components.add(new ComponentDetail(c.component(), blankToNull(c.range()), isCore, shipped));
                    }
                }

                List<ReleaseRange> releaseRanges = new ArrayList<>();
                if (a.affectedReleases() != null && a.affectedReleases().tree() != null) {
                    for (Cves.Piece piece : a.affectedReleases().tree()) {
                        if (piece == null || piece.root() == null) {
                            continue;
                        }
                        List<String> cuts = piece.cuts() != null ? List.copyOf(piece.cuts()) : List.of();
                        releaseRanges.add(new ReleaseRange(piece.root(), cuts));
                    }
                }
                List<String> releasesList = a.affectedReleases() != null
                        && a.affectedReleases().list() != null
                        && !a.affectedReleases().list().isEmpty()
                                ? List.copyOf(a.affectedReleases().list())
                                : relIndex.expandTree(releaseRanges);

                String effectiveSummary = cna != null && cna.title() != null && !cna.title().isBlank()
                        ? cna.title()
                        : (a.summary() != null ? a.summary() : "");
                Severity sev = Severity.parse(a.severity());
                if (sev == null && cna != null) {
                    sev = Severity.parse(cna.severity());
                }
                String publishedRaw = a.published() != null && !a.published().isBlank()
                        ? a.published()
                        : (cna != null && cna.published() != null ? cna.published() : "");
                LocalDate publishedDate = parseDate(publishedRaw);
                ImpactSummary impact = relIndex.summarize(releasesList, releaseRanges, publishedDate);

                out.add(new Entry(
                        primaryId,
                        cveId,
                        ghsaId,
                        anchorId,
                        secondaryAnchorId,
                        source,
                        hasDetailPage,
                        hasDetailPage ? "/cves/detail/" + anchorId + "/" : null,
                        sev != null ? sev.label() : "Unknown",
                        sev != null ? sev.key() : "unknown",
                        publishedDate != null ? publishedDate.toString() : "",
                        publishedDate != null ? DISPLAY_DATE.format(publishedDate) : "—",
                        publishedRaw,
                        effectiveSummary,
                        false,
                        core,
                        List.copyOf(components),
                        releasesList,
                        impact.affectedMinors(),
                        impact.affectedStreams(),
                        List.copyOf(releaseRanges),
                        impact.maintainedImpacts(),
                        impact.unmaintainedRanges(),
                        impact.eolUnfixedRoots(),
                        impact.unfixedMaintainedStreamCount(),
                        impact.patchedMaintainedStreamCount(),
                        impact.eolStreamCount(),
                        impact.preDisclosureCount(),
                        impact.postDisclosureCount(),
                        impact.fixedByDisclosure(),
                        cveId != null ? "https://www.cve.org/CVERecord?id=" + cveId : null,
                        ghsaId != null ? "https://github.com/advisories/" + ghsaId : null));
            }
        }

        // First-party Quarkus CNA advisories not yet synced into _data/cves.yaml go
        // live immediately
        for (Map.Entry<String, CnaAdvisories.Entry> e : cnaByAnchor.entrySet()) {
            String anchorId = e.getKey();
            if (seenAnchors.contains(anchorId)) {
                continue;
            }
            CnaAdvisories.Entry cna = e.getValue();
            String primaryId = anchorId.toUpperCase(Locale.ROOT);
            String cveId = primaryId.startsWith("CVE-") ? primaryId : null;
            seenAnchors.add(anchorId);

            List<ComponentDetail> components = new ArrayList<>();
            if (cna.affectedComponents() != null) {
                for (CnaAdvisories.AffectedComponent c : cna.affectedComponents()) {
                    if (c == null || c.component() == null || c.component().isBlank()) {
                        continue;
                    }
                    components.add(new ComponentDetail(
                            c.component().trim(),
                            blankToNull(c.range()),
                            isQuarkusCoordinate(c.component().trim()),
                            List.of()));
                }
            }
            Severity sev = Severity.parse(cna.severity());
            String publishedRaw = cna.published() != null ? cna.published() : "";
            LocalDate publishedDate = parseDate(publishedRaw);

            // For Quarkus core/extension advisories not yet synced by cves-sync, evaluate
            // version ranges
            // directly against the known Quarkus release tree so /cves/all/, /cves/detail/,
            // and /cves/tree/
            // immediately show affected releases, maintained/EOL impact, and branch cuts.
            EvaluatedReleases evaluated = relIndex.evaluateCoreComponents(components);
            ImpactSummary impact = relIndex.summarize(evaluated.affected(), evaluated.ranges(), publishedDate);

            out.add(new Entry(
                    primaryId,
                    cveId,
                    null,
                    anchorId,
                    null,
                    "quarkus",
                    true,
                    "/cves/detail/" + anchorId + "/",
                    sev != null ? sev.label() : "Unknown",
                    sev != null ? sev.key() : "unknown",
                    publishedDate != null ? publishedDate.toString() : "",
                    publishedDate != null ? DISPLAY_DATE.format(publishedDate) : "—",
                    publishedRaw,
                    cna.title() != null ? cna.title() : "",
                    false,
                    true,
                    List.copyOf(components),
                    evaluated.affected(),
                    impact.affectedMinors(),
                    impact.affectedStreams(),
                    evaluated.ranges(),
                    impact.maintainedImpacts(),
                    impact.unmaintainedRanges(),
                    impact.eolUnfixedRoots(),
                    impact.unfixedMaintainedStreamCount(),
                    impact.patchedMaintainedStreamCount(),
                    impact.eolStreamCount(),
                    impact.preDisclosureCount(),
                    impact.postDisclosureCount(),
                    impact.fixedByDisclosure(),
                    cveId != null ? "https://www.cve.org/CVERecord?id=" + cveId : null,
                    null));
        }

        if (cves != null && cves.pending() != null) {
            for (Cves.Pending p : cves.pending()) {
                if (p == null || p.id() == null || p.id().isBlank()) {
                    continue;
                }
                String cveId = p.id().trim();
                String anchorId = cveId.toLowerCase(Locale.ROOT);
                // If already published in cna-advisories.yaml or cves.yaml, don't duplicate as
                // pending
                if (seenAnchors.contains(anchorId)) {
                    continue;
                }
                List<ComponentDetail> components = new ArrayList<>();
                boolean core = false;
                if (p.artifacts() != null) {
                    for (String art : p.artifacts()) {
                        if (art == null || art.isBlank()) {
                            continue;
                        }
                        boolean isCore = isQuarkusCoordinate(art);
                        if (isCore) {
                            core = true;
                        }
                        components.add(new ComponentDetail(art, null, isCore, List.of()));
                    }
                }
                Severity sev = Severity.parse(p.severity());
                LocalDate publishedDate = parseDate(p.published());
                String cveLink = blankToNull(p.link()) != null ? p.link() : "https://www.cve.org/CVERecord?id=" + cveId;
                out.add(new Entry(
                        cveId,
                        cveId,
                        null,
                        anchorId,
                        null,
                        null,
                        false,
                        null,
                        sev != null ? sev.label() : "Unknown",
                        sev != null ? sev.key() : "unknown",
                        publishedDate != null ? publishedDate.toString() : "",
                        publishedDate != null ? DISPLAY_DATE.format(publishedDate) : "—",
                        p.published() != null ? p.published() : "",
                        p.summary() != null ? p.summary() : "",
                        true,
                        core,
                        List.copyOf(components),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(),
                        0,
                        0,
                        0,
                        0,
                        0,
                        false,
                        cveLink,
                        null));
            }
        }
        out.sort(Comparator.comparing(Entry::publishedSortKey).reversed()
                .thenComparing(Comparator.comparing(Entry::primaryId).reversed()));
        return List.copyOf(out);
    }

    static boolean isQuarkusCoordinate(String ga) {
        if (ga == null) {
            return false;
        }
        int colon = ga.indexOf(':');
        if (colon <= 0) {
            return false;
        }
        String group = ga.substring(0, colon);
        if ("io.quarkus.platform".equals(group)) {
            return false;
        }
        return "io.quarkus".equals(group) || group.startsWith("io.quarkus.");
    }

    static LocalDate parseDate(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(iso.trim()).atZone(ZoneOffset.UTC).toLocalDate();
        } catch (RuntimeException ignored) {
            if (iso.length() >= 10) {
                try {
                    return LocalDate.parse(iso.substring(0, 10));
                } catch (RuntimeException ignored2) {
                    return null;
                }
            }
            return null;
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String minorOfVersion(String v) {
        if (v == null) {
            return "";
        }
        String[] p = v.split("\\.");
        return p.length >= 2 ? p[0] + "." + p[1] : v;
    }

    /**
     * Maven-style version comparator (handles numeric segments and Alpha < Beta <
     * CR < Final/release).
     */
    static int compareVersions(String a, String b) {
        if (a.equals(b)) {
            return 0;
        }
        String[] pa = a.split("[.-]");
        String[] pb = b.split("[.-]");
        int max = Math.max(pa.length, pb.length);
        for (int i = 0; i < max; i++) {
            String sa = i < pa.length ? pa[i] : "";
            String sb = i < pb.length ? pb[i] : "";
            boolean na = sa.matches("\\d+");
            boolean nb = sb.matches("\\d+");
            if (na && nb) {
                int cmp = Integer.compare(Integer.parseInt(sa), Integer.parseInt(sb));
                if (cmp != 0)
                    return cmp;
            } else if (na && sb.isEmpty()) {
                int v = Integer.parseInt(sa);
                if (v != 0)
                    return 1;
            } else if (nb && sa.isEmpty()) {
                int v = Integer.parseInt(sb);
                if (v != 0)
                    return -1;
            } else {
                int qa = qualifierRank(sa);
                int qb = qualifierRank(sb);
                if (qa != qb)
                    return Integer.compare(qa, qb);
                int cmp = sa.compareToIgnoreCase(sb);
                if (cmp != 0)
                    return cmp;
            }
        }
        return 0;
    }

    private static int qualifierRank(String q) {
        if (q == null || q.isEmpty())
            return 4;
        String lower = q.toLowerCase(Locale.ROOT);
        if (lower.equals("final") || lower.equals("ga") || lower.equals("release"))
            return 4;
        if (lower.startsWith("sp"))
            return 5;
        if (lower.startsWith("cr") || lower.startsWith("rc"))
            return 3;
        if (lower.startsWith("beta"))
            return 2;
        if (lower.startsWith("alpha"))
            return 1;
        return 0;
    }

    private static String versionKey(String v) {
        if (v == null) {
            return "";
        }
        String[] parts = v.split("[.-]");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.matches("\\d+")) {
                sb.append(String.format(Locale.ROOT, "%05d.", Integer.parseInt(p)));
            } else {
                sb.append(p.toLowerCase(Locale.ROOT)).append('.');
            }
        }
        return sb.toString();
    }

    private record EvaluatedReleases(List<String> affected, List<ReleaseRange> ranges) {
    }

    private record ImpactSummary(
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

    private static final class ReleaseIndex {
        private final boolean hasMetadata;
        private final List<Release> allReleased;
        private final List<Release> maintainedReleases;
        private final Set<String> maintainedMinors;
        private final Set<String> ltsMinors;
        private final Map<String, String> minorByVersion;
        private final Map<String, String> parentByVersion;
        private final Map<String, List<String>> childrenByVersion;
        private final Map<String, List<String>> scannedChildrenByVersion;
        private final Map<String, LocalDate> dateByVersion;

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
            this.dateByVersion = dateByVersion;
        }

        static ReleaseIndex from(Releases releases, Cves cves, LocalDate today) {
            if (releases == null || releases.releases() == null || releases.releases().isEmpty()) {
                return new ReleaseIndex(false, List.of(), List.of(), Set.of(), Set.of(), Map.of(), Map.of(), Map.of(),
                        Map.of(), Map.of());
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
                    scannedChildrenByVersion, dateByVersion);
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
                    .thenComparing(CveList::compareVersions);
            return affected.stream().sorted(chrono).toList();
        }

        List<VersionOption> versionOptions() {
            if (!hasMetadata) {
                return List.of();
            }
            List<VersionOption> options = new ArrayList<>();
            // Minor streams first (newest first, with maintained/LTS hint)
            for (Release r : allReleased) {
                boolean active = maintainedMinors.contains(r.version());
                String label = r.version() + (r.lts() ? " LTS" : "") + (active ? " (maintained)" : " (EOL)");
                options.add(new VersionOption(r.version(), label));
            }
            // Individual micro releases (newest first)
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
            Set<String> allVersions = minorByVersion.keySet();
            Set<String> affectedSet = new HashSet<>();
            for (String ver : allVersions) {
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
                    .thenComparing(CveList::compareVersions);
            List<String> affectedList = affectedSet.stream().sorted(chrono).toList();

            // Compute tree pieces (roots & cuts) over the release lineage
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

        private static boolean matchesRangeExpr(String version, String expr) {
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
                    .sorted(Comparator.comparing((Map.Entry<String, List<String>> e) -> versionKey(e.getKey())).reversed())
                    .map(e -> {
                        List<String> vers = e.getValue().stream()
                                .sorted(Comparator.comparing(CveList::versionKey))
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

            // 1. Maintained branches (community-active minors: latest + active LTS)
            List<MaintainedBranchImpact> maintainedImpacts = new ArrayList<>();
            int unfixedMaintainedStreams = 0;
            int patchedMaintainedStreams = 0;
            for (Release r : maintainedReleases) {
                List<String> affectedOnBranch = new ArrayList<>();
                // r.micros() is newest first; collect ascending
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
                        .sorted(Comparator.comparing(CveList::versionKey))
                        .toList();
                Micro latestFinal = r.latestMicro();
                String tipVersion = latestFinal != null ? latestFinal.version() : r.micros().get(0).version();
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

            // 2. Collapse EOL-only dead-end roots and build unmaintained/historical ranges
            List<ReleaseRange> bounded = new ArrayList<>();
            List<ReleaseRange> activeUnfixed = new ArrayList<>();
            List<ReleaseRange> eolDeadEnds = new ArrayList<>();

            for (ReleaseRange rr : rawRanges) {
                boolean touchesUnmaintained = pieceTouchesUnmaintained(rr, affectedSet);
                if (!touchesUnmaintained) {
                    // Purely on currently maintained branch(es) — already shown in Maintained
                    // section
                    continue;
                }
                if (!rr.cuts().isEmpty()) {
                    List<String> sortedCuts = rr.cuts().stream()
                            .sorted(Comparator.comparing(CveList::versionKey))
                            .toList();
                    bounded.add(new ReleaseRange(rr.root(), sortedCuts));
                } else if (pieceTouchesMaintained(rr, affectedSet)) {
                    activeUnfixed.add(rr);
                } else {
                    eolDeadEnds.add(rr);
                }
            }

            // Merge EOL-only sibling roots that share a parent_release with a bounded range
            // (e.g. 0.23.0, 0.24.0, 0.25.0, 0.26.0 sharing parent 0.21.0 with 0.27.0 ->
            // fixed in 3.20.6.1...)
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
                    if (versionKey(eol.root()).compareTo(versionKey(cur.root())) < 0) {
                        bounded.set(targetIdx, new ReleaseRange(eol.root(), cur.cuts()));
                    }
                } else {
                    standaloneEolRoots.add(eol.root());
                }
            }

            List<ReleaseRange> unmaintainedRanges = new ArrayList<>(bounded.size() + activeUnfixed.size());
            unmaintainedRanges.addAll(bounded);
            unmaintainedRanges.addAll(activeUnfixed);
            unmaintainedRanges.sort(Comparator.comparing(r -> versionKey(r.root())));

            standaloneEolRoots.sort(Comparator.comparing(CveList::versionKey));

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
    }

    public record VersionOption(String value, String label) {
    }

    public record ComponentDetail(String component, String range, boolean core, List<String> shipped) {
        public String shippedSummary() {
            return String.join(", ", shipped);
        }
    }

    public record ReleaseRange(String root, List<String> cuts) {
        public String cutsSummary() {
            return String.join(", ", cuts);
        }
    }

    public record AffectedStream(String stream, boolean lts, boolean maintained, List<String> releases) {
        public String streamLabel() {
            return lts ? stream + " LTS" : stream;
        }

        public String releasesSummary() {
            return String.join(", ", releases);
        }
    }

    public record MaintainedBranchImpact(
            String branch,
            boolean lts,
            String firstAffected,
            List<String> fixReleases,
            boolean stillAffected) {

        public String branchLabel() {
            return lts ? branch + " LTS" : branch;
        }

        public String fixReleasesSummary() {
            return String.join(", ", fixReleases);
        }
    }

    public record DetailView(
            Entry entry,
            List<String> descriptionParagraphs,
            List<String> remediationParagraphs,
            String cvss,
            String cwe,
            List<String> credits,
            List<String> references) {

        static DetailView of(Entry entry, CnaAdvisories.Entry cna) {
            return new DetailView(
                    entry,
                    splitParagraphs(cna.description()),
                    splitParagraphs(cna.remediation()),
                    blankToNull(cna.cvss()),
                    blankToNull(cna.cwe()),
                    cna.credits() != null
                            ? cna.credits().stream().filter(s -> s != null && !s.isBlank()).map(String::trim).toList()
                            : List.of(),
                    cna.references() != null
                            ? cna.references().stream().filter(s -> s != null && !s.isBlank()).map(String::trim)
                                    .toList()
                            : List.of());
        }

        private static List<String> splitParagraphs(String text) {
            if (text == null || text.isBlank()) {
                return List.of();
            }
            List<String> out = new ArrayList<>();
            for (String block : text.trim().split("\\r?\\n\\s*\\r?\\n")) {
                String trimmed = block.trim();
                if (!trimmed.isEmpty()) {
                    out.add(trimmed);
                }
            }
            return List.copyOf(out);
        }
    }

    public record Entry(
            String primaryId,
            String cveId,
            String ghsaId,
            String anchorId,
            String secondaryAnchorId,
            String source,
            boolean hasDetailPage,
            String detailUrl,
            String severityLabel,
            String severityKey,
            String publishedIso,
            String publishedDisplay,
            String publishedSortKey,
            String summary,
            boolean pending,
            boolean core,
            List<ComponentDetail> components,
            List<String> affectedReleases,
            List<String> affectedMinors,
            List<AffectedStream> affectedStreams,
            List<ReleaseRange> releaseRanges,
            List<MaintainedBranchImpact> maintainedImpacts,
            List<ReleaseRange> unmaintainedRanges,
            List<String> eolUnfixedRoots,
            int unfixedMaintainedStreamCount,
            int patchedMaintainedStreamCount,
            int eolStreamCount,
            int preDisclosureCount,
            int postDisclosureCount,
            boolean fixedByDisclosure,
            String cveLink,
            String ghsaLink) {

        public String allAnchorIds() {
            return secondaryAnchorId != null ? anchorId + " " + secondaryAnchorId : anchorId;
        }

        public String searchText() {
            StringBuilder sb = new StringBuilder();
            sb.append(primaryId);
            if (ghsaId != null && !ghsaId.equals(primaryId)) {
                sb.append(' ').append(ghsaId);
            }
            if (!summary.isEmpty()) {
                sb.append(' ').append(summary);
            }
            for (ComponentDetail c : components) {
                sb.append(' ').append(c.component());
            }
            return sb.toString().toLowerCase(Locale.ROOT);
        }

        public String affectedReleasesSummary() {
            return String.join(", ", affectedReleases);
        }

        public String affectedReleasesTokens() {
            if (affectedReleases.isEmpty()) {
                return "";
            }
            return " " + String.join(" ", affectedReleases).toLowerCase(Locale.ROOT) + " ";
        }

        public String affectedMinorsTokens() {
            if (affectedMinors.isEmpty()) {
                return "";
            }
            return " " + String.join(" ", affectedMinors).toLowerCase(Locale.ROOT) + " ";
        }

        public String eolUnfixedRootsSummary() {
            return String.join(", ", eolUnfixedRoots);
        }

        public boolean hasUnmaintainedImpact() {
            return !unmaintainedRanges.isEmpty() || !eolUnfixedRoots.isEmpty();
        }
    }
}
