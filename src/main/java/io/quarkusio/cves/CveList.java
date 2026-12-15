package io.quarkusio.cves;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import io.quarkusio.releases.Releases;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * View model for {@code /cves/}: every evaluated advisory and pending CVE
 * from {@code _data/cves.yaml} and {@code _data/cna-advisories.yaml},
 * sorted newest-first by publication date, with stable lowercase anchor ids for
 * both CVE and GHSA ids, maintained-vs-EOL release breakdown, collapsed EOL
 * ranges, and version filter options.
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
                List<String> releasesList = relIndex.expandTree(releaseRanges);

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
                ReleaseIndex.ImpactSummary impact = relIndex.summarize(releasesList, releaseRanges, publishedDate);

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
            // version ranges directly against the known Quarkus release tree so /cves/
            // and /cves/detail/ immediately show affected releases, maintained/EOL impact,
            // and branch cuts.
            ReleaseIndex.EvaluatedReleases evaluated;
            try {
                evaluated = relIndex.evaluateCoreComponents(components);
            } catch (IllegalArgumentException unreadableRange) {
                throw new IllegalStateException(
                        "Invalid affected component range for " + primaryId + " in _data/cna-advisories.yaml: "
                                + unreadableRange.getMessage(),
                        unreadableRange);
            }
            ReleaseIndex.ImpactSummary impact = relIndex.summarize(evaluated.affected(), evaluated.ranges(), publishedDate);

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
