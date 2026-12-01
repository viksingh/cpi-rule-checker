package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.FlowStep;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.ProcessModel;
import com.sakiv.cpi.guidelines.model.SequenceFlow;
import com.sakiv.cpi.guidelines.model.Severity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.sakiv.cpi.guidelines.rules.LambdaRule.rule;

/** Enterprise-grade / resource consumption best practices (sections 4.6, 4.15, 4.17). */
final class PerformanceRules {

    private PerformanceRules() {
    }

    static List<IFlowRule> all() {
        return List.of(
                rule("IFL-PRF-001", Severity.ERROR, "4.17 Aggregator",
                        "Never use an Aggregator inside a sub-process", PerformanceRules::aggregatorInSubprocess),
                rule("IFL-PRF-002", Severity.WARNING, "4.17 Multicasting",
                        "No Data Store / Variables access within a parallel multicast", PerformanceRules::parallelMulticastDb),
                rule("IFL-PRF-003", Severity.INFO, "4.15.2 Multicast Pattern / 4.17 Multicasting",
                        "Avoid multicast where possible; consider re-startability", PerformanceRules::multicast),
                rule("IFL-PRF-004", Severity.INFO, "4.17 Enable Streaming",
                        "Enable streaming on splitters", PerformanceRules::splitterStreaming),
                rule("IFL-PRF-005", Severity.INFO, "4.17 XPATHs",
                        "Use absolute XPath expressions instead of relative (//) ones", PerformanceRules::relativeXPath),
                rule("IFL-PRF-006", Severity.WARNING, "4.6 Layout / 4.17 Avoid writing large message parts",
                        "Do not copy the whole message into a header or property", PerformanceRules::bodyInHeader),
                rule("IFL-PRF-007", Severity.INFO, "4.17 Mapping",
                        "Prefer one mapping over several sequential mappings", PerformanceRules::sequentialMappings),
                rule("IFL-PRF-008", Severity.INFO, "4.17 Byte vs String",
                        "Use ByteArray instead of String as XSLT output", PerformanceRules::xsltOutputString),
                rule("IFL-TRX-001", Severity.WARNING, "4.17 Transaction handling",
                        "Avoid mixing JDBC and JMS transactions", PerformanceRules::jdbcJms),
                rule("IFL-TRX-002", Severity.INFO, "4.17 Transaction handling",
                        "Use a single JMS transaction when several JMS components are used", PerformanceRules::jmsTransaction),
                rule("IFL-HDR-001", Severity.INFO, "4.17 SAP_ApplicationID",
                        "Populate SAP_ApplicationID to identify messages", PerformanceRules::applicationId));
    }

    private static void aggregatorInSubprocess(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (ProcessModel p : a.getProcesses()) {
            if (!p.isLocal()) continue;
            p.getSteps().stream().filter(FlowStep::isAggregator).forEach(s ->
                    out.report(s.label(), "Aggregator '" + s.name() + "' is placed inside " + p.label() + ".",
                            "Move the Aggregator to the main Integration Process; aggregators in sub-processes stay allocated in the database."));
        }
    }

    private static void parallelMulticastDb(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (ProcessModel p : a.getProcesses()) {
            boolean parallel = p.getSteps().stream().anyMatch(FlowStep::isParallelMulticast);
            if (!parallel) continue;
            p.getSteps().stream().filter(s -> s.isDataStore() || s.isVariables() || s.isAggregator()).forEach(s ->
                    out.report(s.label(), p.label() + " uses a parallel multicast and also accesses the database in '" + s.name() + "'.",
                            "If this step runs inside a multicast branch, switch to a Sequential Multicast - DB transactions cannot be shared across threads."));
        }
    }

    private static void multicast(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        a.allSteps().filter(s -> "Multicast".equals(s.activityType()) || "SequentialMulticast".equals(s.activityType())).forEach(s ->
                out.report(s.label(), "Multicast '" + s.name() + "' (" + s.cname() + ") duplicates the message to several branches.",
                        "Ensure re-startability/data integrity when one branch fails (e.g. decouple branches via JMS)."));
    }

    private static void splitterStreaming(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        a.allSteps().filter(FlowStep::isSplitter).forEach(s -> {
            String v = a.resolve(s.prop("Streaming")).trim();
            if ("false".equalsIgnoreCase(v)) {
                out.report(s.label(), "Splitter '" + s.name() + "' has streaming disabled.",
                        "Enable streaming so the message is not loaded completely into memory.");
            }
        });
    }

    private static void relativeXPath(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        a.allSteps().forEach(s -> {
            if (s.isSplitter() && s.prop("splitExprValue").trim().startsWith("//")) {
                out.report(s.label(), "Splitter '" + s.name() + "' uses relative XPath '" + s.prop("splitExprValue") + "'.",
                        "Use an absolute path (/Root/Record) - relative XPath is memory-expensive.");
            }
            if (s.isContentModifier()) {
                for (boolean headers : new boolean[]{true, false}) {
                    for (Map<String, String> row : TableValue.contentModifierEntries(s, headers)) {
                        if ("xpath".equalsIgnoreCase(row.getOrDefault("Type", "")) && row.getOrDefault("Value", "").trim().startsWith("//")) {
                            out.report(s.label(), "Content Modifier '" + s.name() + "' uses relative XPath '" + row.get("Value") + "' for "
                                            + row.getOrDefault("Name", "?") + ".",
                                    "Use absolute XPath and read it once into a property instead of evaluating it repeatedly.");
                        }
                    }
                }
            }
        });
        for (ProcessModel p : a.getProcesses()) {
            for (SequenceFlow f : p.getSequenceFlows()) {
                if (f.condition().contains("//")) {
                    out.report("Route '" + f.name() + "' [" + f.id() + "]", "Router condition uses relative XPath: " + f.condition(),
                            "Use absolute XPath, or evaluate once into a property and route on ${property.x}.");
                }
            }
        }
    }

    private static void bodyInHeader(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        a.allSteps().filter(FlowStep::isContentModifier).forEach(s -> {
            for (boolean headers : new boolean[]{true, false}) {
                for (Map<String, String> row : TableValue.contentModifierEntries(s, headers)) {
                    String v = row.getOrDefault("Value", "").replace(" ", "");
                    if (v.equals("${in.body}") || v.equals("${body}")) {
                        out.report(headers ? Severity.WARNING : Severity.INFO, s.label(),
                                "Content Modifier '" + s.name() + "' copies the whole body into "
                                        + (headers ? "header" : "property") + " '" + row.getOrDefault("Name", "?") + "'.",
                                headers ? "Headers are sent to receivers - use a property and delete it once no longer needed."
                                        : "Only keep the full payload in a property when necessary and delete it afterwards.");
                    }
                }
            }
        });
    }

    private static void sequentialMappings(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (ProcessModel p : a.getProcesses()) {
            Map<String, FlowStep> byId = new HashMap<>();
            p.getSteps().forEach(s -> byId.put(s.id(), s));
            for (SequenceFlow f : p.getSequenceFlows()) {
                FlowStep s = byId.get(f.sourceRef());
                FlowStep t = byId.get(f.targetRef());
                if (s != null && t != null && s.isMapping() && t.isMapping()) {
                    out.report(s.label(), "Mapping '" + s.name() + "' is directly followed by mapping '" + t.name() + "'.",
                            "Combine sequential mappings where possible - each mapping step increases memory consumption.");
                }
            }
        }
    }

    private static void xsltOutputString(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        a.allSteps().filter(s -> s.isMapping() && "String".equalsIgnoreCase(s.prop("mappingoutputformat"))).forEach(s ->
                out.report(s.label(), "XSLT mapping '" + s.name() + "' outputs String.",
                        "Choose ByteArray output unless the next step needs a String."));
    }

    private static void jdbcJms(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        boolean jdbc = a.getAdapters().stream().anyMatch(ad -> ad.isType("JDBC"));
        boolean jms = a.getAdapters().stream().anyMatch(ad -> ad.isType("JMS"));
        if (jdbc && jms) {
            out.report("iFlow", "The iFlow uses both JDBC and JMS adapters.",
                    "Cloud Integration has no distributed transactions - separate JDBC and JMS processing to avoid duplicates.");
        }
    }

    private static void jmsTransaction(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        long jms = a.getAdapters().stream().filter(ad -> ad.isType("JMS", "XI", "AS2")).count();
        if (jms < 2) return;
        for (ProcessModel p : a.getProcesses()) {
            if (p.isLocal()) continue;
            String th = p.getProps().getOrDefault("transactionalHandling", "");
            if (!th.toUpperCase().contains("JMS")) {
                out.report(p.label(), p.label() + " uses " + jms + " JMS/XI/AS2 channels with transaction handling '" + th + "'.",
                        "Set transaction handling to 'Required for JMS' so only one JMS transaction is opened.");
            }
        }
    }

    private static void applicationId(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        boolean set = a.getIflwXml() != null && a.getIflwXml().contains("SAP_ApplicationID")
                || a.getScripts().values().stream().anyMatch(c -> c.contains("SAP_ApplicationID"));
        boolean senderHttp = a.getAdapters().stream().anyMatch(ad -> ad.isSender() && ad.isType("HTTPS", "SOAP", "IDOC"));
        if (!set) {
            out.report("iFlow", "SAP_ApplicationID is not populated" + (senderHttp ? " (unless the sender passes the HTTP header)" : "") + ".",
                    "Set header SAP_ApplicationID (Content Modifier / script) to a business key for message monitoring search.");
        }
    }
}
