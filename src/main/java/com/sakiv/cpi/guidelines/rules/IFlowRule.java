package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.Finding;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Severity;

import java.util.List;

/** Base class for rules that evaluate a single iFlow. */
public abstract class IFlowRule implements Rule {

    private final String id;
    private final String title;
    private final String section;
    private final Severity severity;

    protected IFlowRule(String id, Severity severity, String section, String title) {
        this.id = id;
        this.title = title;
        this.section = section;
        this.severity = severity;
    }

    @Override public String id() { return id; }
    @Override public String title() { return title; }
    @Override public String section() { return section; }
    @Override public Severity defaultSeverity() { return severity; }

    public abstract void check(IFlowArtifact a, RuleConfig cfg, Reporter out);

    /** Collects findings for one rule/artifact pair. */
    public static final class Reporter {
        private final Rule rule;
        private final Severity severity;
        private final IFlowArtifact artifact;
        private final String packageName;
        private final List<Finding> sink;

        public Reporter(Rule rule, Severity severity, IFlowArtifact artifact, String packageName, List<Finding> sink) {
            this.rule = rule;
            this.severity = severity;
            this.artifact = artifact;
            this.packageName = packageName;
            this.sink = sink;
        }

        public void report(String location, String message, String recommendation) {
            report(severity, location, message, recommendation);
        }

        /** Report with an explicit severity (used when a rule has graded outcomes). */
        public void report(Severity sev, String location, String message, String recommendation) {
            sink.add(new Finding(rule.id(), sev, rule.section(), rule.title(), packageName,
                    artifact == null ? "" : artifact.displayName(),
                    artifact == null ? "" : artifact.getId(),
                    location, message, recommendation));
        }
    }
}
