package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.Finding;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.IntegrationPackage;
import com.sakiv.cpi.guidelines.model.Severity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Package-level and cross-iFlow rules (sections 4.7.3, 4.16.2, 4.16.3, 4.16.6). */
final class PortfolioRules {

    private PortfolioRules() {
    }

    static List<PortfolioRule> all() {
        return List.of(new PackageName(), new ValueMappingName(), new DuplicateScripts());
    }

    static final class PackageName extends PortfolioRule {
        PackageName() {
            super("PKG-NAM-001", Severity.WARNING, "4.16.2 / 4.16.3 Integration Packages",
                    "Package name: <Company> <FunctionalArea> <Scenario>[_<Env>] or playpen Z*");
        }

        @Override
        public void check(List<IntegrationPackage> packages, List<IFlowArtifact> iflows, RuleConfig cfg, Severity sev, List<Finding> out) {
            Pattern custom = cfg.pattern("naming.package.pattern", "^MyCompany( \\S+)+$");
            Pattern playpen = cfg.pattern("naming.playpenPackagePattern", "^Z[A-Z0-9_]+$");
            for (IntegrationPackage p : packages) {
                String n = p.getName() == null ? "" : p.getName().trim();
                if (!custom.matcher(n).matches() && !playpen.matcher(n).matches()) {
                    out.add(finding(sev, n, "(package)", p.getTechnicalName(), "Package '" + n + "'",
                            "Package name '" + n + "' does not match the custom (" + custom.pattern() + ") or playpen ("
                                    + playpen.pattern() + ") convention.",
                            "Use '<Company> <Functional Area> <Integration Scenario>' (e.g. 'MyCompany HR Employees'); set naming.package.pattern to your prefix. "
                                    + "Ignore for unmodified SAP standard packages, or disable PKG-NAM-001 for them."));
                }
            }
        }
    }

    static final class ValueMappingName extends PortfolioRule {
        ValueMappingName() {
            super("PKG-NAM-002", Severity.WARNING, "4.16.6 Value Mapping",
                    "Value Mapping name: VM <Source> to <Target> <Conversion>");
        }

        @Override
        public void check(List<IntegrationPackage> packages, List<IFlowArtifact> iflows, RuleConfig cfg, Severity sev, List<Finding> out) {
            Pattern p = cfg.pattern("naming.valueMapping.pattern", "^VM \\S.* to \\S.*\\s\\S.*$");
            for (IntegrationPackage pkg : packages) {
                for (IntegrationPackage.Resource r : pkg.resourcesOfType("ValueMapping")) {
                    String n = r.bestName().replaceAll("(?i)\\.zip$", "");
                    if (!p.matcher(n).matches()) {
                        out.add(finding(sev, pkg.getName(), n, r.id(), "Value Mapping '" + n + "'",
                                "Value Mapping '" + n + "' does not follow 'VM <Source System> to <Target System> <Conversion Details>'.",
                                "Example: 'VM Ariba to S4H UOM code Conversion'."));
                    }
                }
            }
        }
    }

    static final class DuplicateScripts extends PortfolioRule {
        DuplicateScripts() {
            super("IFL-SCR-006", Severity.INFO, "4.7.3 Script Collection",
                    "Reusable scripts belong in a Script Collection");
        }

        @Override
        public void check(List<IntegrationPackage> packages, List<IFlowArtifact> iflows, RuleConfig cfg, Severity sev, List<Finding> out) {
            Map<String, List<String[]>> byHash = new LinkedHashMap<>();
            for (IFlowArtifact a : iflows) {
                for (Map.Entry<String, String> s : a.getScripts().entrySet()) {
                    String normalized = ScriptRules.stripComments(s.getValue()).replaceAll("\\s+", "");
                    if (normalized.length() < 80) continue;
                    byHash.computeIfAbsent(sha(normalized), k -> new ArrayList<>())
                            .add(new String[]{a.displayName(), a.getId(), s.getKey(), a.getPackageName()});
                }
            }
            for (List<String[]> uses : byHash.values()) {
                long distinctFlows = uses.stream().map(u -> u[0]).distinct().count();
                if (distinctFlows < 2) continue;
                String where = String.join(", ", uses.stream().map(u -> u[0] + " (" + u[2].substring(u[2].lastIndexOf('/') + 1) + ")").toList());
                for (String[] u : uses) {
                    out.add(finding(sev, u[3], u[0], u[1], u[2],
                            "Identical script is copied into " + distinctFlows + " iFlows: " + where + ".",
                            "Move the script to a Script Collection and reference it from each iFlow."));
                }
            }
        }

        private static String sha(String s) {
            try {
                return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
            } catch (Exception e) {
                return Integer.toHexString(s.hashCode());
            }
        }
    }
}
