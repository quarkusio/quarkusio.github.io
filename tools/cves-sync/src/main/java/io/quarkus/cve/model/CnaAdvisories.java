package io.quarkus.cve.model;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.quarkus.cve.util.Log;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Human-authored Quarkus CNA advisories in {@code _data/cna-advisories.yaml}.
 * Never overwritten by {@code cves-sync}; loaded during report generation to publish new
 * Quarkus-sourced advisories and supplement existing or pending CVEs.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CnaAdvisories {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    public Map<String, Entry> advisories = new LinkedHashMap<>();

    @JsonAnySetter
    public void putAdvisory(String id, Entry entry) {
        if (id != null && !id.isBlank() && entry != null) {
            advisories.put(id, entry);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Entry {
        public String severity;
        public String published;
        public String title;
        public String description;
        public String remediation;
        public String cvss;
        public String cwe;
        public List<String> credits = new ArrayList<>();
        public List<String> references = new ArrayList<>();
        public List<AffectedComponent> affectedComponents = new ArrayList<>();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AffectedComponent {
        public String component;
        public String range;
    }

    /** Reads {@code file} if present; returns an empty {@link CnaAdvisories} when the file does not exist or is empty. */
    public static CnaAdvisories read(File file) throws IOException {
        if (file == null || !file.exists()) {
            return new CnaAdvisories();
        }
        CnaAdvisories loaded = YAML.readValue(file, CnaAdvisories.class);
        if (loaded == null) {
            return new CnaAdvisories();
        }
        if (loaded.advisories == null) {
            loaded.advisories = new LinkedHashMap<>();
        }
        return loaded;
    }

    /** Converts every valid entry into a {@link UnifiedVuln} with {@link UnifiedVuln.Source#QUARKUS}. */
    public List<UnifiedVuln> toUnifiedVulns() {
        List<UnifiedVuln> out = new ArrayList<>();
        if (advisories == null || advisories.isEmpty()) {
            return out;
        }
        for (Map.Entry<String, Entry> e : advisories.entrySet()) {
            String rawId = e.getKey();
            Entry entry = e.getValue();
            if (rawId == null || rawId.isBlank() || entry == null) {
                continue;
            }
            String id = rawId.trim().toUpperCase(Locale.ROOT);
            out.add(UnifiedVuln.fromCna(id, entry));
        }
        if (!out.isEmpty()) {
            Log.log(1, "Loaded %d advisory(ies) from cna-advisories.yaml", out.size());
        }
        return out;
    }
}
