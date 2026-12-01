package com.sakiv.cpi.guidelines;

import com.sakiv.cpi.guidelines.model.Finding;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.IntegrationPackage;
import com.sakiv.cpi.guidelines.model.Severity;
import com.sakiv.cpi.guidelines.rules.Rule;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Result of a guideline check run. */
public record CheckReport(
        List<String> inputs,
        ZonedDateTime generatedAt,
        List<IntegrationPackage> packages,
        List<IFlowArtifact> iflows,
        List<Rule> rules,
        List<Finding> findings,
        List<String> loadWarnings) {

    public long count(Severity s) {
        return findings.stream().filter(f -> f.severity() == s).count();
    }

    public List<Finding> findingsFor(IFlowArtifact a) {
        return findings.stream().filter(f -> f.artifactName().equals(a.displayName())
                && java.util.Objects.equals(f.artifactId(), a.getId())).toList();
    }

    /** PASS (no errors/warnings), WARN (warnings only) or FAIL (errors). */
    public static String status(List<Finding> fs) {
        if (fs.stream().anyMatch(f -> f.severity() == Severity.ERROR)) return "FAIL";
        if (fs.stream().anyMatch(f -> f.severity() == Severity.WARNING)) return "WARN";
        return "PASS";
    }

    public Map<String, Long> countsByRule() {
        return findings.stream().collect(Collectors.groupingBy(Finding::ruleId, TreeMap::new, Collectors.counting()));
    }
}
