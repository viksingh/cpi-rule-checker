package com.sakiv.cpi.guidelines.report;

import com.sakiv.cpi.guidelines.CheckReport;
import com.sakiv.cpi.guidelines.model.Finding;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Severity;

import java.util.List;

/** Plain-text console report grouped by iFlow. */
public final class TextReport {

    private TextReport() {
    }

    public static String render(CheckReport r) {
        StringBuilder b = new StringBuilder();
        b.append("SAP Integration Suite - iFlow Guideline Check\n");
        b.append("=============================================\n");
        b.append("Inputs   : ").append(String.join(", ", r.inputs())).append('\n');
        b.append("Packages : ").append(r.packages().size()).append("   iFlows: ").append(r.iflows().size())
                .append("   Rules: ").append(r.rules().size()).append('\n');
        b.append("Findings : ").append(r.count(Severity.ERROR)).append(" errors, ")
                .append(r.count(Severity.WARNING)).append(" warnings, ")
                .append(r.count(Severity.INFO)).append(" info\n\n");

        for (IFlowArtifact a : r.iflows()) {
            List<Finding> fs = r.findingsFor(a);
            b.append("[").append(CheckReport.status(fs)).append("] ").append(a.displayName());
            if (a.getVersion() != null) b.append("  v").append(a.getVersion());
            if (a.getPackageName() != null) b.append("  (package: ").append(a.getPackageName()).append(')');
            b.append('\n');
            for (Finding f : fs) {
                b.append(String.format("   %-7s %-12s %s%n", f.severity(), f.ruleId(), f.message()));
                b.append(String.format("   %-7s %-12s at: %s | fix: %s%n", "", "", f.location(), f.recommendation()));
            }
            b.append('\n');
        }
        List<Finding> portfolio = r.findings().stream()
                .filter(f -> r.iflows().stream().noneMatch(a -> a.displayName().equals(f.artifactName()))).toList();
        if (!portfolio.isEmpty()) {
            b.append("Package / cross-iFlow findings\n");
            for (Finding f : portfolio) {
                b.append(String.format("   %-7s %-12s %s%n", f.severity(), f.ruleId(), f.message()));
            }
            b.append('\n');
        }
        if (!r.loadWarnings().isEmpty()) {
            b.append("Load warnings\n");
            r.loadWarnings().forEach(w -> b.append("   ").append(w).append('\n'));
        }
        return b.toString();
    }
}
