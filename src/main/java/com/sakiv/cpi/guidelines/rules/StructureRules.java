package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.Adapter;
import com.sakiv.cpi.guidelines.model.Bounds;
import com.sakiv.cpi.guidelines.model.FlowStep;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Participant;
import com.sakiv.cpi.guidelines.model.ProcessModel;
import com.sakiv.cpi.guidelines.model.SequenceFlow;
import com.sakiv.cpi.guidelines.model.Severity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.sakiv.cpi.guidelines.rules.LambdaRule.rule;

/** Process structure, events, error handling, layout and versioning (sections 4.4, 4.6, 4.9, 4.11). */
final class StructureRules {

    private StructureRules() {
    }

    static List<IFlowRule> all() {
        return List.of(
                rule("IFL-PROC-001", Severity.ERROR, "4.4.3 / 4.6 Integration Process",
                        "More than 10 flow steps require a Local Integration Process", StructureRules::stepLimit),
                rule("IFL-PROC-002", Severity.WARNING, "4.6 Layout of Integration Flows",
                        "Process still too large - modularize further", StructureRules::processTooLarge),
                rule("IFL-EVT-001", Severity.ERROR, "4.4.4 Integration Flow Steps - Event",
                        "Timer Start Event must not be set to 'Run Once'", StructureRules::timerRunOnce),
                rule("IFL-ERR-001", Severity.ERROR, "4.11.2 Exception Handling",
                        "Integration Process must have an Exception Subprocess", StructureRules::mainException),
                rule("IFL-ERR-002", Severity.ERROR, "4.11.2 Exception Handling",
                        "Each Local Integration Process must have its own Exception Subprocess", StructureRules::localException),
                rule("IFL-ERR-003", Severity.WARNING, "4.11.2 Exception Handling",
                        "Exception Subprocess must contain handling steps", StructureRules::emptyException),
                rule("IFL-ERR-004", Severity.WARNING, "4.11 Alerting and Error Handling",
                        "Errors must be forwarded to the common alerting iFlow (Alert Notification)", StructureRules::alerting),
                rule("IFL-ERR-005", Severity.WARNING, "4.11.2 Exception Handling",
                        "Asynchronous iFlows must end the Exception Subprocess with an Error End event", StructureRules::asyncErrorEnd),
                rule("IFL-ERR-006", Severity.INFO, "4.11.2 Exception Handling (Outsourcing alerting)",
                        "Exception handling should capture message, stack trace and MPL ID for alerting", StructureRules::errorDetails),
                rule("IFL-RES-001", Severity.WARNING, "4.16.10 Scripts / 4.6 Readability",
                        "Unused schema files (XSD/WSDL/EDMX) should be removed", StructureRules::unusedSchemas),
                rule("IFL-MOD-001", Severity.ERROR, "4.7 Modularization and Re-usability",
                        "ProcessDirect receiver must not call a sender of the same iFlow", StructureRules::selfProcessDirect),
                rule("IFL-LAY-001", Severity.WARNING, "4.16.4 / 4.6 Layout",
                        "Senders on the left, receivers on the right of the Integration Process", StructureRules::participantPlacement),
                rule("IFL-LAY-002", Severity.WARNING, "4.6 Layout of Integration Flows",
                        "Avoid overlapping process steps", StructureRules::overlappingSteps),
                rule("IFL-LAY-003", Severity.INFO, "4.6 Layout of Integration Flows",
                        "Flow direction must be left-to-right and top-to-bottom", StructureRules::flowDirection),
                rule("IFL-VER-001", Severity.WARNING, "4.9 Versioning Standards",
                        "Version must follow MAJOR.MINOR.PATCH starting at 1.0.0", StructureRules::versioning));
    }

    private static void stepLimit(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        int max = cfg.getInt("process.maxSteps", 10);
        long total = a.getProcesses().stream().mapToLong(ProcessModel::flowStepCount).sum();
        boolean hasLocal = a.getProcesses().stream().anyMatch(ProcessModel::isLocal);
        if (total > max && !hasLocal) {
            out.report("iFlow", "iFlow has " + total + " flow steps and no Local Integration Process (limit " + max + ").",
                    "Move logical units (mapping, enrichment, lookups) into named Local Integration Processes and call them via Process Call.");
        }
    }

    private static void processTooLarge(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        int max = cfg.getInt("process.maxSteps", 10);
        boolean hasLocal = a.getProcesses().stream().anyMatch(ProcessModel::isLocal);
        if (!hasLocal) return; // covered by IFL-PROC-001
        for (ProcessModel p : a.getProcesses()) {
            long n = p.flowStepCount();
            if (n > max) {
                out.report(p.label(), p.label() + " contains " + n + " flow steps (limit " + max + ").",
                        "Split the logic into smaller, well-named Local Integration Processes.");
            }
        }
    }

    private static void timerRunOnce(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        a.allSteps().filter(FlowStep::isTimerStart).forEach(s -> {
            String raw = s.prop("scheduleKey");
            String v = a.resolve(raw).replace(" ", "");
            if (v.contains("fireNow=true") || v.toLowerCase().contains("runonce")) {
                out.report(s.label(), "Timer '" + s.name() + "' is configured to 'Run Once'"
                                + (raw.contains("{{") ? " (via externalized parameter " + raw + ")" : "") + ".",
                        "Use a recurring schedule (or an externalized schedule set per tenant) so the flow does not poll immediately after deployment to Production.");
            }
        });
    }

    private static void mainException(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (ProcessModel p : a.getProcesses()) {
            if (!p.isLocal() && p.getExceptionSubprocesses().isEmpty()) {
                out.report(p.label(), p.label() + " has no Exception Subprocess.",
                        "Add an Exception Subprocess that captures ${exception.message}, MPL ID and iFlow name and forwards them to the alerting iFlow; end with Error End (async) or End Message (sync).");
            }
        }
    }

    private static void localException(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (ProcessModel p : a.getProcesses()) {
            if (p.isLocal() && p.getExceptionSubprocesses().isEmpty()) {
                out.report(p.label(), p.label() + " has no Exception Subprocess.",
                        "Model an Exception Subprocess inside every Local Integration Process.");
            }
        }
    }

    private static void emptyException(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (ProcessModel p : a.getProcesses()) {
            for (ProcessModel.ExceptionSubprocess ex : p.getExceptionSubprocesses()) {
                if (ex.flowStepCount() == 0) {
                    out.report(p.label() + " / " + ex.name(), "Exception Subprocess '" + ex.name() + "' only contains start/end events.",
                            "Define the handling steps (capture error details, set status, notify alerting iFlow).");
                }
            }
        }
    }

    private static void alerting(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        List<ProcessModel.ExceptionSubprocess> all = new ArrayList<>();
        a.getProcesses().forEach(p -> all.addAll(p.getExceptionSubprocesses()));
        if (all.isEmpty()) return; // covered by IFL-ERR-001/002
        boolean forwards = false;
        for (ProcessModel.ExceptionSubprocess ex : all) {
            for (FlowStep s : ex.steps()) {
                if ("serviceTask".equals(s.bpmnType()) || "ProcessCallElement".equals(s.activityType())
                        || s.activityType().equals("ExternalCall") || s.activityType().equals("Send")
                        || hasOutgoingAdapter(a, s.id())) {
                    forwards = true;
                }
            }
        }
        if (!forwards) {
            out.report("Exception Subprocess", "No Exception Subprocess calls an external/alerting flow (no Send, Request Reply or Process Call found).",
                    "Forward error details via a ProcessDirect Send to the common alerting iFlow that publishes to SAP Alert Notification Service.");
        }
    }

    private static final List<String> SYNC_SENDERS = List.of("HTTPS", "SOAP", "HCIOData", "OData", "REST");

    /** Async = timer-started or only asynchronous sender channels (JMS, XI, SFTP, IDoc, AS2, Mail ...). */
    static boolean isAsynchronous(IFlowArtifact a) {
        boolean syncSender = a.getAdapters().stream().anyMatch(ad -> ad.isSender() && SYNC_SENDERS.stream().anyMatch(ad::isType));
        if (syncSender) return false;
        boolean timer = a.getProcesses().stream().filter(p -> !p.isLocal())
                .flatMap(p -> p.getSteps().stream()).anyMatch(FlowStep::isTimerStart);
        boolean asyncSender = a.getAdapters().stream().anyMatch(Adapter::isSender);
        return timer || asyncSender;
    }

    private static void asyncErrorEnd(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        if (!isAsynchronous(a)) return;
        for (ProcessModel p : a.getProcesses()) {
            if (p.isLocal()) continue;
            for (ProcessModel.ExceptionSubprocess ex : p.getExceptionSubprocesses()) {
                List<FlowStep> ends = ex.steps().stream().filter(s -> "endEvent".equals(s.bpmnType())).toList();
                boolean failing = ends.stream().anyMatch(s -> s.eventDefinition().equals("error") || s.eventDefinition().equals("escalation")
                        || s.cname().equals("ErrorEndEvent") || s.cname().equals("EscalationEndEvent"));
                if (!ends.isEmpty() && !failing) {
                    out.report(p.label() + " / " + ex.name(), "Exception Subprocess '" + ex.name() + "' of an asynchronous iFlow ends with "
                                    + ends.stream().map(FlowStep::name).toList() + " (End Message), so failed messages show status Completed.",
                            "End the Exception Subprocess with an Error End event so the MPL status is Failed and monitoring/alerting picks it up.");
                }
            }
        }
    }

    private static void errorDetails(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (ProcessModel p : a.getProcesses()) {
            for (ProcessModel.ExceptionSubprocess ex : p.getExceptionSubprocesses()) {
                if (ex.flowStepCount() == 0) continue; // covered by IFL-ERR-003
                StringBuilder text = new StringBuilder();
                for (FlowStep s : ex.steps()) {
                    s.props().values().forEach(v -> text.append(v).append('\n'));
                    if (s.isScript()) {
                        String fn = s.prop("script");
                        a.getScripts().forEach((k, v) -> { if (!fn.isBlank() && k.endsWith(fn)) text.append(v); });
                    }
                }
                List<String> missing = new ArrayList<>();
                for (String token : cfg.getList("errorHandling.requiredDetails", "exception.message,exception.stacktrace,SAP_MessageProcessingLogID")) {
                    if (!text.toString().contains(token)) missing.add(token);
                }
                if (!missing.isEmpty()) {
                    out.report(p.label() + " / " + ex.name(), "Exception Subprocess '" + ex.name() + "' does not capture " + missing + ".",
                            "Pass ${exception.message}, ${exception.stacktrace}, SAP_MessageProcessingLogID, start/end time, status and iFlow name to the alerting iFlow.");
                }
            }
        }
    }

    private static void unusedSchemas(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (String path : a.getSchemaContents().keySet()) {
            String file = path.substring(path.lastIndexOf('/') + 1);
            boolean used = (a.getIflwXml() != null && a.getIflwXml().contains(file))
                    || a.getMappingContents().values().stream().anyMatch(c -> c.contains(file))
                    || a.getScripts().values().stream().anyMatch(c -> c.contains(file))
                    || a.getSchemaContents().entrySet().stream().anyMatch(e -> !e.getKey().equals(path) && e.getValue().contains(file));
            if (!used) {
                out.report(path, "Schema file '" + file + "' is not referenced by any mapping, step or other schema.",
                        "Remove unused resources before promotion to keep the iFlow readable and small.");
            }
        }
    }

    private static boolean hasOutgoingAdapter(IFlowArtifact a, String stepId) {
        return a.getAdapters().stream().anyMatch(ad -> stepId.equals(ad.sourceRef()));
    }

    private static void selfProcessDirect(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        List<String> senderAddresses = a.getAdapters().stream()
                .filter(ad -> ad.isType("ProcessDirect") && ad.isSender())
                .map(ad -> a.resolve(ad.prop("address")).trim()).filter(s -> !s.isEmpty()).toList();
        for (Adapter ad : a.getAdapters()) {
            if (ad.isType("ProcessDirect") && ad.isReceiver()) {
                String addr = a.resolve(ad.prop("address")).trim();
                if (!addr.isEmpty() && senderAddresses.contains(addr)) {
                    out.report(ad.label(), "ProcessDirect receiver address '" + addr + "' points to this iFlow's own sender.",
                            "Call a separate, reusable iFlow (or use a Local Integration Process for internal re-use).");
                }
            }
        }
    }

    private static void participantPlacement(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (Adapter ad : a.getAdapters()) {
            Participant system;
            String stepId;
            if (ad.isSender()) {
                system = participant(a, ad.sourceRef());
                stepId = ad.targetRef();
            } else if (ad.isReceiver()) {
                system = participant(a, ad.targetRef());
                stepId = ad.sourceRef();
            } else {
                continue;
            }
            if (system == null || system.isProcessPool()) continue;
            Optional<ProcessModel> proc = a.processOf(stepId);
            if (proc.isEmpty()) continue;
            Optional<Participant> pool = a.poolOfProcess(proc.get().getId());
            Bounds sb = a.getShapes().get(system.id());
            Bounds pb = pool.map(p -> a.getShapes().get(p.id())).orElse(null);
            if (sb == null || pb == null) continue;
            if (ad.isSender() && sb.centerX() > pb.x()) {
                out.report("Participant '" + system.name() + "'", "Sender '" + system.name() + "' is not placed to the left of " + proc.get().label() + ".",
                        "Place sender participants on the left and receivers on the right of the Integration Process.");
            } else if (ad.isReceiver() && sb.centerX() < pb.right()) {
                out.report("Participant '" + system.name() + "'", "Receiver '" + system.name() + "' is not placed to the right of " + proc.get().label() + ".",
                        "Place receiver participants on the right of the Integration Process.");
            }
        }
    }

    private static Participant participant(IFlowArtifact a, String id) {
        return a.getParticipants().stream().filter(p -> p.id().equals(id)).findFirst().orElse(null);
    }

    private static void overlappingSteps(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (ProcessModel p : a.getProcesses()) {
            List<FlowStep> steps = new ArrayList<>(p.getSteps());
            p.getExceptionSubprocesses().forEach(e -> steps.addAll(e.steps()));
            for (int i = 0; i < steps.size(); i++) {
                Bounds bi = a.getShapes().get(steps.get(i).id());
                if (bi == null) continue;
                for (int j = i + 1; j < steps.size(); j++) {
                    Bounds bj = a.getShapes().get(steps.get(j).id());
                    if (bj != null && bi.overlaps(bj)) {
                        out.report(steps.get(i).label(), "Step " + steps.get(i).label() + " overlaps " + steps.get(j).label() + ".",
                                "Expand the canvas and arrange steps so they do not overlap.");
                    }
                }
            }
        }
    }

    private static void flowDirection(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        int tolerance = cfg.getInt("layout.tolerancePx", 20);
        for (ProcessModel p : a.getProcesses()) {
            int backwards = 0;
            String example = null;
            for (SequenceFlow f : p.getSequenceFlows()) {
                Bounds s = a.getShapes().get(f.sourceRef());
                Bounds t = a.getShapes().get(f.targetRef());
                if (s == null || t == null) continue;
                boolean leftwards = t.centerX() < s.centerX() - tolerance;
                boolean downwards = t.centerY() > s.centerY() + tolerance;
                if (leftwards && !downwards) {
                    backwards++;
                    if (example == null) example = f.sourceRef() + " -> " + f.targetRef();
                }
            }
            if (backwards > 0) {
                out.report(p.label(), backwards + " sequence flow(s) run backwards (right-to-left without moving down) (e.g. " + example + ").",
                        "Keep the main flow on a straight horizontal line from left to right; branch downwards.");
            }
        }
    }

    private static void versioning(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        String v = a.getVersion();
        if (v == null || v.isBlank()) return;
        if (!v.matches("\\d+\\.\\d+\\.\\d+")) {
            out.report("MANIFEST.MF", "Version '" + v + "' is not in MAJOR.MINOR.PATCH format.",
                    "Use semantic versions: 1.0.0 initial, 1.0.x for fixes/QA changes, 1.1.x when new systems are added.");
        } else if (v.startsWith("0.")) {
            out.report("MANIFEST.MF", "Version '" + v + "' is below 1.0.0.",
                    "Custom developments must start at version 1.0.0.");
        }
    }
}
