package com.sakiv.cpi.guidelines.report;

import com.sakiv.cpi.guidelines.CheckReport;
import com.sakiv.cpi.guidelines.model.Finding;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Severity;
import com.sakiv.cpi.guidelines.rules.Rule;

import java.util.List;

/** Machine-readable JSON report (for CI pipelines / dashboards). */
public final class JsonReport {

    private JsonReport() {
    }

    public static String render(CheckReport r) {
        StringBuilder b = new StringBuilder("{\n");
        b.append("  \"generatedAt\": ").append(q(r.generatedAt().toString())).append(",\n");
        b.append("  \"summary\": {\"packages\": ").append(r.packages().size())
                .append(", \"iflows\": ").append(r.iflows().size())
                .append(", \"errors\": ").append(r.count(Severity.ERROR))
                .append(", \"warnings\": ").append(r.count(Severity.WARNING))
                .append(", \"info\": ").append(r.count(Severity.INFO)).append("},\n");
        b.append("  \"iflows\": [\n");
        for (int i = 0; i < r.iflows().size(); i++) {
            IFlowArtifact a = r.iflows().get(i);
            List<Finding> fs = r.findingsFor(a);
            b.append("    {\"name\": ").append(q(a.displayName())).append(", \"id\": ").append(q(a.getId()))
                    .append(", \"version\": ").append(q(a.getVersion())).append(", \"package\": ").append(q(a.getPackageName()))
                    .append(", \"status\": ").append(q(CheckReport.status(fs)))
                    .append(", \"errors\": ").append(fs.stream().filter(f -> f.severity() == Severity.ERROR).count())
                    .append(", \"warnings\": ").append(fs.stream().filter(f -> f.severity() == Severity.WARNING).count())
                    .append(", \"source\": ").append(q(a.getSourcePath())).append('}')
                    .append(i < r.iflows().size() - 1 ? ",\n" : "\n");
        }
        b.append("  ],\n  \"findings\": [\n");
        for (int i = 0; i < r.findings().size(); i++) {
            Finding f = r.findings().get(i);
            b.append("    {\"ruleId\": ").append(q(f.ruleId())).append(", \"severity\": ").append(q(f.severity().name()))
                    .append(", \"section\": ").append(q(f.section())).append(", \"rule\": ").append(q(f.ruleTitle()))
                    .append(", \"package\": ").append(q(f.packageName())).append(", \"iflow\": ").append(q(f.artifactName()))
                    .append(", \"iflowId\": ").append(q(f.artifactId())).append(", \"location\": ").append(q(f.location()))
                    .append(", \"message\": ").append(q(f.message())).append(", \"recommendation\": ").append(q(f.recommendation()))
                    .append('}').append(i < r.findings().size() - 1 ? ",\n" : "\n");
        }
        b.append("  ],\n  \"rules\": [\n");
        for (int i = 0; i < r.rules().size(); i++) {
            Rule rule = r.rules().get(i);
            b.append("    {\"id\": ").append(q(rule.id())).append(", \"severity\": ").append(q(rule.defaultSeverity().name()))
                    .append(", \"section\": ").append(q(rule.section())).append(", \"title\": ").append(q(rule.title())).append('}')
                    .append(i < r.rules().size() - 1 ? ",\n" : "\n");
        }
        b.append("  ],\n  \"loadWarnings\": [");
        for (int i = 0; i < r.loadWarnings().size(); i++) {
            b.append(i == 0 ? "" : ", ").append(q(r.loadWarnings().get(i)));
        }
        b.append("]\n}\n");
        return b.toString();
    }

    static String q(String s) {
        if (s == null) return "null";
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.append('"').toString();
    }
}
