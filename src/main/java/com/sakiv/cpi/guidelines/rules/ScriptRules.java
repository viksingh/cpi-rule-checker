package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.FlowStep;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Severity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static com.sakiv.cpi.guidelines.rules.LambdaRule.rule;

/** Groovy / JavaScript usage, payload logging and script hygiene (sections 4.4.5, 4.4.11, 4.12.2, 4.16.10). */
final class ScriptRules {

    private static final Pattern STRING_BODY = Pattern.compile("getBody\\s*\\(\\s*(java\\.lang\\.)?String(\\.class)?\\s*\\)");
    private static final Pattern XML_PARSE_TEXT = Pattern.compile("new\\s+Xml(Slurper|Parser)\\s*\\([^)]*\\)\\s*\\.\\s*parseText\\s*\\(");
    private static final Pattern BINDING = Pattern.compile("@Field\\b|\\bbinding\\s*\\.");
    private static final Pattern PAYLOAD_LOG = Pattern.compile("addAttachmentAsString|addAttachment\\s*\\(");

    private ScriptRules() {
    }

    static List<IFlowRule> all() {
        return List.of(
                rule("IFL-SCR-001", Severity.INFO, "4.4.5 Transformation - Script",
                        "Groovy is preferred over JavaScript", ScriptRules::javascript),
                rule("IFL-SCR-002", Severity.WARNING, "4.4.11.1 Java script and Groovy considerations",
                        "Stream the body into XmlSlurper/XmlParser instead of converting it to String", ScriptRules::stringBody),
                rule("IFL-SCR-003", Severity.WARNING, "4.4.11.1 Java script and Groovy considerations",
                        "Avoid binding (script-global) variables in Groovy", ScriptRules::bindingVariables),
                rule("IFL-SCR-004", Severity.WARNING, "4.16.10 Scripts",
                        "Scripts must be commented", ScriptRules::comments),
                rule("IFL-SCR-005", Severity.WARNING, "4.16.10 Scripts",
                        "Test / unused scripts must be removed before promotion", ScriptRules::unusedScripts),
                rule("IFL-LOG-001", Severity.WARNING, "4.12.2 Payload Logging",
                        "Payload logging must be switchable via an externalized parameter", ScriptRules::loggingSwitch),
                rule("IFL-LOG-002", Severity.WARNING, "4.12.2 Payload Logging",
                        "Payload logging must not be used more than once per iFlow", ScriptRules::loggingOnce));
    }

    private static void javascript(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        a.allSteps().filter(s -> s.isScript() && "JavaScript".equalsIgnoreCase(s.subActivityType())).forEach(s ->
                out.report(s.label(), "Script step '" + s.name() + "' uses JavaScript (" + s.prop("script") + ").",
                        "Use Groovy, which is the standard in SAP content, unless JavaScript is justified."));
    }

    private static void stringBody(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (Map.Entry<String, String> s : groovy(a)) {
            String code = stripComments(s.getValue());
            if (STRING_BODY.matcher(code).find() && XML_PARSE_TEXT.matcher(code).find()) {
                out.report(s.getKey(), "Script reads the body as String and parses it with parseText().",
                        "Use message.getBody(java.io.Reader) and new XmlSlurper().parse(reader) to stream large payloads.");
            }
        }
    }

    private static void bindingVariables(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (Map.Entry<String, String> s : groovy(a)) {
            if (BINDING.matcher(stripComments(s.getValue())).find()) {
                out.report(s.getKey(), "Script uses @Field / binding variables.",
                        "Binding variables stay in memory until undeploy and are not thread-safe; use local variables or exchange properties.");
            }
        }
    }

    private static void comments(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        int minLines = cfg.getInt("script.commentCheck.minLines", 15);
        double minRatio = Double.parseDouble(cfg.get("script.commentCheck.minRatio", "0.05"));
        for (Map.Entry<String, String> s : a.getScripts().entrySet()) {
            String[] lines = s.getValue().split("\\R");
            int code = 0;
            int comment = 0;
            boolean inBlock = false;
            for (String l : lines) {
                String t = l.trim();
                if (t.isEmpty()) continue;
                if (inBlock || t.startsWith("/*")) {
                    comment++;
                    inBlock = !t.contains("*/");
                } else if (t.startsWith("//") || t.startsWith("*")) {
                    comment++;
                } else {
                    code++;
                    if (t.contains("//")) comment++;
                }
            }
            if (code >= minLines && comment < Math.max(1, code * minRatio)) {
                out.report(s.getKey(), "Script has " + code + " lines of code but only " + comment + " comment line(s).",
                        "Document the purpose, inputs/outputs and pseudocode of the script.");
            }
        }
    }

    private static void unusedScripts(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        Set<String> referenced = new HashSet<>();
        a.allSteps().filter(FlowStep::isScript).forEach(s -> {
            String f = s.prop("script");
            if (!f.isBlank() && s.prop("scriptBundleId").isBlank()) referenced.add(f.substring(f.lastIndexOf('/') + 1));
        });
        Pattern testName = cfg.pattern("script.testNamePattern", "(?i).*(test|debug|dummy|sample|tmp|temp|copy).*");
        for (String path : a.getScripts().keySet()) {
            String file = path.substring(path.lastIndexOf('/') + 1);
            String base = file.replaceAll("\\.\\w+$", "");
            boolean used = referenced.contains(file)
                    || (a.getIflwXml() != null && a.getIflwXml().contains(file))
                    || a.getMappingContents().values().stream().anyMatch(c -> c.contains(file) || c.contains("script/" + base))
                    || a.getScripts().entrySet().stream().anyMatch(e -> !e.getKey().equals(path) && e.getValue().contains(base));
            if (!used) {
                out.report(path, "Script '" + file + "' is not referenced by any flow step.",
                        "Remove unused or test scripts before promoting the iFlow.");
            } else if (testName.matcher(file.replaceAll("\\.\\w+$", "")).matches()) {
                out.report(path, "Script '" + file + "' looks like a test/debug script.",
                        "Remove test scripts from the integration flow prior to promotion to new environments.");
            }
        }
    }

    /** Script steps that log payloads: local scripts calling addAttachmentAsString or script-collection loggers. */
    static List<FlowStep> payloadLoggingSteps(IFlowArtifact a) {
        List<FlowStep> res = new ArrayList<>();
        a.allSteps().filter(FlowStep::isScript).forEach(s -> {
            String file = s.prop("script");
            String fn = file.substring(file.lastIndexOf('/') + 1);
            String content = a.getScripts().entrySet().stream()
                    .filter(e -> e.getKey().endsWith("/" + fn) || e.getKey().equals(fn))
                    .map(Map.Entry::getValue).findFirst().orElse(null);
            boolean logs = content != null ? PAYLOAD_LOG.matcher(content).find()
                    : fn.toLowerCase(Locale.ROOT).matches(".*(payload|log).*");
            if (logs) res.add(s);
        });
        return res;
    }

    private static void loggingSwitch(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        List<FlowStep> steps = payloadLoggingSteps(a);
        if (steps.isEmpty()) return;
        Pattern switchName = cfg.pattern("logging.switchParameterPattern", "(?i).*(log|trace|debug|attach).*");
        boolean hasSwitch = a.externalizedParameterNames().stream().anyMatch(n -> switchName.matcher(n).matches());
        if (!hasSwitch) {
            out.report(steps.get(0).label(), "Payload logging (" + steps.size() + " step(s)) is not controlled by an externalized parameter.",
                    "Add an externalized switch (e.g. {{EnablePayloadLogging}}, default off) and only log when it is on.");
        }
    }

    private static void loggingOnce(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        // logging inside Exception Subprocesses is the accepted "error scenario" case (4.17 Storing Payloads)
        List<FlowStep> steps = payloadLoggingSteps(a).stream().filter(s -> !s.inExceptionSubprocess()).toList();
        if (steps.size() > 1) {
            out.report(steps.get(1).label(), "Payload logging is used " + steps.size() + " times: "
                            + steps.stream().map(FlowStep::name).toList() + ".",
                    "Log the payload at most once per iFlow outside error handling (or use the generic payload logging iFlow / script collection).");
        }
    }

    private static List<Map.Entry<String, String>> groovy(IFlowArtifact a) {
        return a.getScripts().entrySet().stream()
                .filter(e -> e.getKey().toLowerCase(Locale.ROOT).matches(".*\\.(groovy|gsh)$")).toList();
    }

    static String stripComments(String code) {
        return code.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)^\\s*//.*$", "");
    }
}
