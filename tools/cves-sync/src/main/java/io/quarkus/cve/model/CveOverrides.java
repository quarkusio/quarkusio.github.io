package io.quarkus.cve.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.quarkus.cve.util.Log;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Upstream dependency CVE range overrides and false-positive suppressions in
 * {@code _data/cve-overrides.yaml}. Never overwritten by {@code cves-sync}.
 *
 * Unlike {@link CnaAdvisories} (first-party Quarkus CNA advisories), entries here
 * provide Maven version ranges for third-party dependencies when GHSA/OSV lack them,
 * or mark false-positive pending matches as {@code notAffected: true}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CveOverrides {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    public Map<String, Entry> overrides = new LinkedHashMap<>();

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Entry {
        public boolean notAffected;
        public String reason;
        public String severity;
        public String published;
        public String summary;
        public List<CnaAdvisories.AffectedComponent> affectedComponents = new ArrayList<>();
    }

    /** Reads {@code file} if present; returns an empty {@link CveOverrides} when missing or empty. */
    public static CveOverrides read(File file) throws IOException {
        if (file == null || !file.exists()) {
            return new CveOverrides();
        }
        CveOverrides loaded = YAML.readValue(file, CveOverrides.class);
        if (loaded == null) {
            return new CveOverrides();
        }
        if (loaded.overrides == null) {
            loaded.overrides = new LinkedHashMap<>();
        }
        return loaded;
    }

    /** Uppercase CVE IDs explicitly marked {@code notAffected: true}. */
    public Set<String> notAffectedIds() {
        Set<String> out = new LinkedHashSet<>();
        if (overrides == null) {
            return out;
        }
        for (Map.Entry<String, Entry> e : overrides.entrySet()) {
            if (e.getKey() != null && !e.getKey().isBlank() && e.getValue() != null && e.getValue().notAffected) {
                out.add(e.getKey().trim().toUpperCase(Locale.ROOT));
            }
        }
        return out;
    }

    /** Converts every non-{@code notAffected} override with affected components into a {@link UnifiedVuln}. */
    public List<UnifiedVuln> toUnifiedVulns() {
        List<UnifiedVuln> out = new ArrayList<>();
        if (overrides == null || overrides.isEmpty()) {
            return out;
        }
        for (Map.Entry<String, Entry> e : overrides.entrySet()) {
            String rawId = e.getKey();
            Entry entry = e.getValue();
            if (rawId == null || rawId.isBlank() || entry == null || entry.notAffected) {
                continue;
            }
            if (entry.affectedComponents == null || entry.affectedComponents.isEmpty()) {
                continue;
            }
            String id = rawId.trim().toUpperCase(Locale.ROOT);
            out.add(UnifiedVuln.fromOverride(id, entry));
        }
        if (!out.isEmpty()) {
            Log.log(1, "Loaded %d dependency override(s) from cve-overrides.yaml", out.size());
        }
        return out;
    }
}
