package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.Finding;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.IntegrationPackage;
import com.sakiv.cpi.guidelines.model.Severity;

import java.util.List;

/** Base class for rules that look at packages or across all loaded iFlows. */
public abstract class PortfolioRule implements Rule {

    private final String id;
    private final String title;
    private final String section;
    private final Severity severity;

    protected PortfolioRule(String id, Severity severity, String section, String title) {
        this.id = id;
        this.title = title;
        this.section = section;
        this.severity = severity;
    }

    @Override public String id() { return id; }
    @Override public String title() { return title; }
    @Override public String section() { return section; }
    @Override public Severity defaultSeverity() { return severity; }

    public abstract void check(List<IntegrationPackage> packages, List<IFlowArtifact> iflows, RuleConfig cfg,
                               Severity severity, List<Finding> out);

    protected Finding finding(Severity sev, String pkg, String artifact, String artifactId, String location,
                              String message, String recommendation) {
        return new Finding(id, sev, section, title, pkg, artifact, artifactId, location, message, recommendation);
    }
}
