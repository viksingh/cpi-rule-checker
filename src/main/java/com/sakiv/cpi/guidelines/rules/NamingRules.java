package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.Adapter;
import com.sakiv.cpi.guidelines.model.FlowStep;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Participant;
import com.sakiv.cpi.guidelines.model.ProcessModel;
import com.sakiv.cpi.guidelines.model.Severity;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static com.sakiv.cpi.guidelines.rules.LambdaRule.rule;

/** Naming conventions (section 4.16). All patterns are configurable in default-rules.properties. */
final class NamingRules {

    private NamingRules() {
    }

    static List<IFlowRule> all() {
        return List.of(
                rule("IFL-NAM-001", Severity.WARNING, "4.16 Naming Convention",
                        "Flow steps must not keep default names", NamingRules::defaultStepNames),
                rule("IFL-NAM-002", Severity.WARNING, "4.16.4 Integration Flow",
                        "iFlow name: <Source> to <Target> <Operation> <Object>[_<Env>]", NamingRules::iflowName),
                rule("IFL-NAM-003", Severity.WARNING, "4.16.10 Connectors",
                        "Channel name: <Object|Description>_<AdapterType>_<Sender|Receiver>", NamingRules::channelName),
                rule("IFL-NAM-004", Severity.WARNING, "4.16.7 Sender/Receiver",
                        "Participants named after the business system, without tier or SID", NamingRules::participantName),
                rule("IFL-NAM-005", Severity.WARNING, "4.16.9 Mapping",
                        "Mapping name: <Source...>_to_<Target...>", NamingRules::mappingName),
                rule("IFL-NAM-006", Severity.WARNING, "4.16.11 Endpoints",
                        "Endpoint address: /<version>/<ProcessName>", NamingRules::endpointName),
                rule("IFL-NAM-007", Severity.WARNING, "4.16.12 Message Queues",
                        "JMS queue name: JMS_<ProcessName>", NamingRules::queueName),
                rule("IFL-NAM-008", Severity.WARNING, "4.16.13 / 4.16.14 Persistence and Variables",
                        "Data Store / Persist / Variables step naming", NamingRules::persistenceStepName),
                rule("IFL-NAM-009", Severity.WARNING, "4.16.10 Scripts",
                        "Script name: <Function> in UpperCamelCase", NamingRules::scriptName),
                rule("IFL-NAM-010", Severity.WARNING, "4.16.8 Process",
                        "Local Integration Process / Exception Subprocess must have descriptive names", NamingRules::processNames));
    }

    private static void defaultStepNames(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        Pattern def = cfg.pattern("naming.defaultStepNamePattern", DEFAULT_STEP_NAMES);
        a.allSteps().filter(FlowStep::isFlowStep).forEach(s -> {
            String n = s.name() == null ? "" : s.name().trim();
            if (n.isEmpty() || def.matcher(n).matches()) {
                out.report(s.label(), "Step " + s.label() + " uses a default/empty name.",
                        "Give the step a concise, meaningful name describing what it does (e.g. 'Set SAP_ApplicationID').");
            }
        });
    }

    static final String DEFAULT_STEP_NAMES = "(?i)^(Content Modifier|Groovy Script|JavaScript|Script|Request Reply|Send|Content Enricher|"
            + "Poll Enrich|Router|Message Mapping|XSLT Mapping|Operation Mapping|Mapping|General Splitter|Iterating Splitter|"
            + "IDoc Splitter|EDI Splitter|Zip Splitter|Tar Splitter|PKCS#7/CMS Splitter|Splitter|Gather|Join|Multicast|"
            + "Parallel Multicast|Sequential Multicast|Filter|Write Variables|Data Store Operations|Write|Get|Select|Delete|"
            + "Data Store Write|Data Store Get|Data Store Select|Data Store Delete|Persist|Process Call|Looping Process Call|"
            + "Idempotent Process Call|JSON to XML Converter|XML to JSON Converter|CSV to XML Converter|XML to CSV Converter|"
            + "EDI to XML Converter|XML to EDI Converter|Converter|Base64 Encoder|Base64 Decoder|ZIP Compression|ZIP Decompression|"
            + "GZIP Compression|GZIP Decompression|MIME Multipart Encoder|MIME Multipart Decoder|Encoder|Decoder|Message Digest|"
            + "XML Validator|EDI Validator|Encryptor|Decryptor|PGP Encryptor|PGP Decryptor|PKCS7 Encryptor|PKCS7 Decryptor|"
            + "Simple Signer|XML Signer|PKCS7 Signer|Signer|Verifier|XML Signature Verifier|PKCS7 Signature Verifier|Aggregator|"
            + "ID Mapping|XML Modifier|Message Transform Bean|Timer|Exception Subprocess|Local Integration Process|"
            + "Error End|Error Start|Escalation End|End Message|Message End|Terminate Message|Start Timer)\\s*\\d*$";

    private static void iflowName(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        String name = a.getName();
        if (name == null || name.isBlank()) return;
        Pattern playpenPkg = cfg.pattern("naming.playpenPackagePattern", "^Z[A-Z0-9_]+$");
        if (a.getPackageName() != null && playpenPkg.matcher(a.getPackageName()).matches()) {
            Pattern p = cfg.pattern("naming.playpenIflowPattern", "^[A-Za-z]+_\\S.*$");
            if (!p.matcher(name).matches()) {
                out.report("iFlow name", "Playpen iFlow '" + name + "' does not follow <DeveloperName>_<DescriptiveName>.",
                        "Rename to e.g. 'JSmith_SFTPPollingPOC'.");
            }
            return;
        }
        Pattern p = cfg.pattern("naming.iflow.pattern", "^\\S.* to \\S.*\\s\\S.*$");
        if (!p.matcher(name).matches()) {
            out.report("iFlow name", "iFlow name '" + name + "' does not follow '<Source System> to <Target System> <Operation> <Business Object>'.",
                    "Example: 'SuccessFactors to S4HANA Create Employee ID' (copies may add _UAT / _SIT / _PRE).");
        }
        int us = name.lastIndexOf('_');
        if (us > 0) {
            String suffix = name.substring(us + 1);
            List<String> envs = cfg.getList("naming.environmentSuffixes", "UAT,SIT,PRE");
            if (suffix.matches("[A-Z]{2,4}") && !envs.contains(suffix)) {
                out.report("iFlow name", "iFlow name suffix '_" + suffix + "' is not an allowed environment suffix " + envs + ".",
                        "Only add an environment suffix to copies; never to the original (DEV) or PRD artefact.");
            }
        }
    }

    private static void channelName(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        Pattern p = cfg.pattern("naming.channel.pattern", "^[A-Za-z0-9]+_[A-Za-z0-9]+_(Sender|Receiver)$");
        for (Adapter ad : a.getAdapters()) {
            String n = ad.name() == null ? "" : ad.name().trim();
            if (!p.matcher(n).matches()) {
                out.report(ad.label(), "Channel name '" + (n.isEmpty() ? "(empty)" : n) + "' does not follow <Object|Description>_<AdapterType>_<Sender|Receiver>.",
                        "Example: 'MaterialMaster_" + ad.componentType() + "_" + (ad.isSender() ? "Sender" : "Receiver") + "'.");
            } else {
                String dir = n.substring(n.lastIndexOf('_') + 1);
                if (!dir.equalsIgnoreCase(ad.direction())) {
                    out.report(ad.label(), "Channel name '" + n + "' says " + dir + " but the channel is a " + ad.direction() + ".",
                            "Align the name suffix with the channel direction.");
                }
            }
        }
    }

    private static void participantName(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        Pattern def = cfg.pattern("naming.defaultParticipantPattern", "(?i)^(Sender|Receiver|Participant|Integration Process)\\s*\\d*$");
        Pattern tier = cfg.pattern("naming.systemTierPattern",
                "(?i).*(^|[_\\s-])(DEV|QA|QAS|TST|TEST|UAT|SIT|REG|PRD|PROD|PRE|NONPROD|NON-PROD)([_\\s-]|$).*|.*\\b[A-Z0-9]{3}[_\\s-]?(CLNT)?\\d{3}\\b.*");
        for (Participant p : a.getParticipants()) {
            if (p.isProcessPool()) continue;
            String n = p.name() == null ? "" : p.name().trim();
            if (n.isEmpty() || def.matcher(n).matches()) {
                out.report("Participant '" + n + "' [" + p.id() + "]", "Participant uses the default name '" + n + "'.",
                        "Name participants after the business application, e.g. S4HANA, SuccessFactors_EC, Ariba.");
            } else if (tier.matcher(n).matches()) {
                out.report("Participant '" + n + "' [" + p.id() + "]", "Participant name '" + n + "' contains a system tier or SID.",
                        "Remove tier/SID - names are transported to every environment.");
            }
        }
    }

    private static void mappingName(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        Pattern p = cfg.pattern("naming.mapping.pattern", "^[A-Za-z0-9]+_to_[A-Za-z0-9_]+$");
        Set<String> names = new LinkedHashSet<>();
        a.allSteps().filter(FlowStep::isMapping).forEach(s -> {
            String n = s.prop("mappingname");
            if (!n.isBlank() && !n.contains("${") && s.prop("messageMappingBundleId").isBlank()) names.add(n);
        });
        for (String f : a.getMappingFiles()) {
            String file = f.substring(f.lastIndexOf('/') + 1);
            names.add(file.replaceAll("\\.[^.]+$", ""));
        }
        for (String n : names) {
            if (!p.matcher(n).matches()) {
                out.report("Mapping '" + n + "'", "Mapping '" + n + "' does not follow <SourceObject><Action><Category>_to_<TargetObject><Action><Category>.",
                        "Example: MaterialMasterCreateRequest_to_MATMAS_MATMAS03 (IDoc: replace '.' with '_').");
            }
        }
    }

    private static void endpointName(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        Pattern p = cfg.pattern("naming.endpoint.pattern", "^/v\\d+/[A-Za-z][A-Za-z0-9]*(/[A-Za-z0-9]+)*$");
        for (Adapter ad : a.getAdapters()) {
            if (!ad.isSender()) continue;
            String raw = ad.prop("urlPath").isBlank() ? ad.prop("address") : ad.prop("urlPath");
            if (raw.isBlank() || ad.isType("ProcessDirect")) continue;
            String v = a.resolve(raw).trim();
            if (v.contains("{{")) continue; // value not known at design time
            if (!p.matcher(v).matches()) {
                out.report(ad.label(), "Endpoint '" + v + "' does not follow /<version>/<ProcessName>.",
                        "Example: /v1/PurchaseOrderReplication");
            }
        }
    }

    private static void queueName(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        Pattern p = cfg.pattern("naming.queue.pattern", "^JMS_[A-Za-z0-9_]+$");
        for (Adapter ad : a.getAdapters()) {
            if (!ad.isType("JMS")) continue;
            for (String k : List.of("QueueName_inbound", "QueueName_outbound", "QueueName")) {
                String v = a.resolve(ad.prop(k)).trim();
                if (v.isEmpty() || v.contains("{{") || v.contains("${")) continue;
                if (!p.matcher(v).matches()) {
                    out.report(ad.label(), "Queue '" + v + "' does not follow JMS_<ProcessName>.",
                            "Example: JMS_PurchaseOrders, JMS_Errors");
                }
            }
        }
    }

    private static void persistenceStepName(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        Pattern ds = cfg.pattern("naming.datastore.pattern", "^(Write|Get|Delete|Select) \\S.*$");
        Pattern persist = cfg.pattern("naming.persist.pattern", "^Persist \\S.*$");
        Pattern vars = cfg.pattern("naming.variables.pattern", "(?i)^(Local|Global) (Constant|Expression|Header|Property|XPath) \\S.*$");
        a.allSteps().forEach(s -> {
            String n = s.name() == null ? "" : s.name().trim();
            if (s.isDataStore() && !ds.matcher(n).matches()) {
                out.report(s.label(), "Data Store step '" + n + "' should be named '<Write|Get|Delete|Select> <Process>'.",
                        "Example: 'Write Customer Details'");
            } else if (s.isPersist() && !persist.matcher(n).matches()) {
                out.report(s.label(), "Persist step '" + n + "' should be named 'Persist <Process>'.", "Example: 'Persist Customer Details'");
            } else if (s.isVariables() && !vars.matcher(n).matches()) {
                out.report(s.label(), "Write Variables step '" + n + "' should be named '<Local|Global> <Type> <Process>'.",
                        "Example: 'Local Constant Customer Flag'");
            }
        });
    }

    private static void scriptName(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        Pattern p = cfg.pattern("naming.script.pattern", "^[A-Z][A-Za-z0-9]*\\.(groovy|gsh|js)$");
        for (String path : a.getScripts().keySet()) {
            String file = path.substring(path.lastIndexOf('/') + 1);
            if (!p.matcher(file).matches()) {
                out.report(path, "Script file '" + file + "' should be named after its function in UpperCamelCase.",
                        "Examples: RemoveHeader.groovy, Base64Encode.groovy, GenericPayloadLogger.groovy");
            }
        }
    }

    private static void processNames(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        Pattern def = cfg.pattern("naming.defaultProcessNamePattern",
                "(?i)^(Local Integration Process|Integration Process|Exception Subprocess|Exception|Process)\\s*\\d*$");
        for (ProcessModel p : a.getProcesses()) {
            if (p.isLocal() && def.matcher(p.getName().trim()).matches()) {
                out.report(p.label(), "Local Integration Process keeps the default name '" + p.getName() + "'.",
                        "Name it after the module's operation, e.g. 'Query Order Item Details'.");
            }
            for (ProcessModel.ExceptionSubprocess ex : p.getExceptionSubprocesses()) {
                if (ex.name() == null || ex.name().isBlank() || def.matcher(ex.name().trim()).matches()) {
                    out.report(p.label() + " / " + ex.name(), "Exception Subprocess keeps the default name '" + ex.name() + "'.",
                            "Use a descriptive name, e.g. 'Handle Order Replication Errors'.");
                }
            }
        }
    }
}
