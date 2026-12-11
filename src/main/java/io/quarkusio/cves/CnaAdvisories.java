package io.quarkusio.cves;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.quarkiverse.roq.data.runtime.annotations.DataMapping;

/**
 * Bound representation of {@code _data/cna-advisories.yaml}, read by Roq at build time.
 * Holds human-authored security advisories published by Quarkus (CNA scope) as well as
 * supplemental details for existing or pending CVEs.
 */
@DataMapping("cna-advisories")
@JsonIgnoreProperties(ignoreUnknown = true)
public record CnaAdvisories(Map<String, Entry> advisories) {

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public CnaAdvisories {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Entry(
            String severity,
            String published,
            String title,
            String description,
            String remediation,
            String cvss,
            String cwe,
            List<String> credits,
            List<String> references,
            @JsonProperty("affectedComponents") List<AffectedComponent> affectedComponents) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AffectedComponent(String component, String range) {
    }
}
