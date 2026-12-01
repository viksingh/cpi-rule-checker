package com.sakiv.cpi.guidelines;

import com.sakiv.cpi.guidelines.io.ArchiveLoader;
import com.sakiv.cpi.guidelines.model.Finding;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Severity;
import com.sakiv.cpi.guidelines.rules.IFlowRule;
import com.sakiv.cpi.guidelines.rules.PortfolioRule;
import com.sakiv.cpi.guidelines.rules.Rule;
import com.sakiv.cpi.guidelines.rules.RuleConfig;
import com.sakiv.cpi.guidelines.rules.RuleRegistry;

import java.io.IOException;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Loads archives and runs all enabled rules. Usable as a library (e.g. from the JavaFX UI or a CI job). */
public class GuidelineChecker {

    private final RuleConfig config;

    public GuidelineChecker(RuleConfig config) {
        this.config = config;
    }

    public CheckReport check(List<Path> inputs) throws IOException {
        ArchiveLoader.LoadResult loaded = new ArchiveLoader().load(inputs);
        List<Finding> findings = new ArrayList<>();
        List<String> warnings = new ArrayList<>(loaded.warnings());

        for (IFlowArtifact a : loaded.iflows()) {
            for (IFlowRule rule : RuleRegistry.iflowRules()) {
                if (!config.isEnabled(rule)) continue;
                try {
                    rule.check(a, config, new IFlowRule.Reporter(rule, config.severity(rule), a, a.getPackageName(), findings));
                } catch (RuntimeException ex) {
                    warnings.add("Rule " + rule.id() + " failed on " + a.displayName() + ": " + ex);
                }
            }
        }
        for (PortfolioRule rule : RuleRegistry.portfolioRules()) {
            if (!config.isEnabled(rule)) continue;
            try {
                rule.check(loaded.packages(), loaded.iflows(), config, config.severity(rule), findings);
            } catch (RuntimeException ex) {
                warnings.add("Rule " + rule.id() + " failed: " + ex);
            }
        }

        Severity min = Severity.parse(config.get("report.minSeverity", "INFO"));
        List<Finding> filtered = findings.stream()
                .filter(f -> f.severity().atLeast(min))
                .sorted(Comparator.comparing((Finding f) -> nz(f.packageName()))
                        .thenComparing(f -> nz(f.artifactName()))
                        .thenComparing(Finding::severity)
                        .thenComparing(Finding::ruleId))
                .toList();
        List<Rule> active = RuleRegistry.all().stream().filter(config::isEnabled).toList();
        return new CheckReport(inputs.stream().map(Path::toString).toList(), ZonedDateTime.now(),
                loaded.packages(), loaded.iflows(), active, filtered, warnings);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
