package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.FlowStep;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Severity;

import java.util.List;
import java.util.Map;

import static com.sakiv.cpi.guidelines.rules.LambdaRule.rule;

/** Data Store, Variables and Persist steps (sections 4.4.8, 4.9, 4.17). */
final class PersistenceRules {

    private PersistenceRules() {
    }

    static List<IFlowRule> all() {
        return List.of(
                rule("IFL-PER-001", Severity.ERROR, "4.4.8 Persistence / 4.9 Versioning",
                        "Data Store and Variables must not use 'Global' visibility", PersistenceRules::globalVisibility),
                rule("IFL-PER-002", Severity.WARNING, "4.4.8 Persistence",
                        "Data Store / Variables expiration must be a fixed number of days", PersistenceRules::expiration),
                rule("IFL-PER-003", Severity.INFO, "4.17 Storing Payloads",
                        "Data Store payloads should be encrypted if they contain sensitive data", PersistenceRules::encryption),
                rule("IFL-PER-004", Severity.INFO, "4.17 Storing Payloads",
                        "Persist step stores payloads in the tenant database", PersistenceRules::persist));
    }

    private static void globalVisibility(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        a.allSteps().forEach(s -> {
            if (s.isDataStore() && "global".equalsIgnoreCase(a.resolve(s.prop("visibility")).trim())) {
                out.report(s.label(), "Data Store operation '" + s.name() + "' (" + s.cname() + ") uses Global visibility"
                                + storage(s) + ".",
                        "Use 'Integration Flow' visibility unless sharing across iFlows is an absolute necessity (and documented).");
            }
            if (s.isVariables()) {
                boolean global = "global".equalsIgnoreCase(s.prop("visibility").trim());
                for (Map<String, String> row : TableValue.rows(s.prop("variable"))) {
                    if (row.values().stream().anyMatch(v -> v.trim().equalsIgnoreCase("global"))) global = true;
                }
                if (global) {
                    out.report(s.label(), "Write Variables step '" + s.name() + "' defines a Global variable.",
                            "Use local (iFlow-scoped) variables; global variables break multiple iFlow versions/copies in one tenant.");
                }
            }
        });
    }

    private static String storage(FlowStep s) {
        String n = s.prop("storageName");
        return n.isBlank() ? "" : " on data store '" + n + "'";
    }

    private static void expiration(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        a.allSteps().filter(s -> (s.isDataStore() && "put".equalsIgnoreCase(s.cname())) || s.isVariables()).forEach(s -> {
            String raw = s.prop("expire");
            String v = a.resolve(raw).trim();
            if (!v.matches("\\d+") || Integer.parseInt(v) <= 0) {
                out.report(s.label(), "'" + s.name() + "' has no fixed expiration period (expire='" + raw + "').",
                        "Set the expiration period to a fixed number of days after which entries are deleted.");
            }
        });
    }

    private static void encryption(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        a.allSteps().filter(s -> s.isDataStore() && "put".equalsIgnoreCase(s.cname())).forEach(s -> {
            if ("false".equalsIgnoreCase(a.resolve(s.prop("encrypt")).trim())) {
                out.report(s.label(), "Data Store write '" + s.name() + "' stores payloads unencrypted" + storage(s) + ".",
                        "Enable 'Encrypt Stored Message' when the payload contains sensitive data; prefer queues over data stores for payloads.");
            }
        });
    }

    private static void persist(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        a.allSteps().filter(FlowStep::isPersist).forEach(s ->
                out.report(s.label(), "Persist step '" + s.name() + "' stores the message payload.",
                        "Only persist payloads where explicitly needed (ideally error scenarios); avoid business-sensitive data."));
    }
}
