package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.Adapter;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Severity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.sakiv.cpi.guidelines.rules.LambdaRule.rule;

/** Externalisation of volatile configuration (section 4.8). */
final class ExternalizationRules {

    private ExternalizationRules() {
    }

    static List<IFlowRule> all() {
        return List.of(
                rule("IFL-EXT-001", Severity.WARNING, "4.8 Externalize volatile iFlow configurations",
                        "Environment-specific adapter values (host, URL, e-mail, credential, location) must be externalized",
                        ExternalizationRules::environmentValues),
                rule("IFL-EXT-002", Severity.INFO, "4.8 Externalize volatile iFlow configurations",
                        "Timeouts and payload size limits should be configurable", ExternalizationRules::timeouts),
                rule("IFL-EXT-003", Severity.WARNING, "4.8 Externalize volatile iFlow configurations",
                        "Custom iFlows must use externalized parameters", ExternalizationRules::noParameters));
    }

    private static void environmentValues(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        List<String> keys = cfg.getList("externalize.keys",
                "address,Address,BasicAuthCredentialName,CommunicationComponentReceiver,CommunicationComponentSender,httpAddressWithoutQuery,host,url,server,to,from,cc,bcc,credentialName,credential_name,alias,"
                        + "user,privateKeyAlias,locationID,location_id,scc_location_id,proxyHost,proxyPort");
        List<String> skipTypes = cfg.getList("externalize.skipAdapterTypes", "ProcessDirect,JMS");
        for (Adapter ad : a.getAdapters()) {
            if (skipTypes.stream().anyMatch(ad::isType)) continue;
            List<String> hard = new ArrayList<>();
            List<String> senderKeys = cfg.getList("externalize.senderKeys", "host,server,credentialName,credential_name,alias,user,location_id,locationID");
            for (String k : keys) {
                if (ad.isSender() && !senderKeys.contains(k)) continue; // e.g. inbound endpoint paths are not environment specific
                String v = ad.prop(k).trim();
                if (!v.isEmpty() && !IFlowArtifact.isExternalizedOrDynamic(v)) hard.add(k + "='" + abbreviate(v) + "'");
            }
            if (!hard.isEmpty()) {
                out.report(ad.label(), ad.label() + " has hard-coded environment specific values: " + String.join(", ", hard) + ".",
                        "Externalize these values ({{parameter}}) so they can be configured per tenant without editing the iFlow.");
            }
        }
    }

    private static void timeouts(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (Adapter ad : a.getAdapters()) {
            List<String> hard = new ArrayList<>();
            for (Map.Entry<String, String> e : ad.props().entrySet()) {
                String k = e.getKey();
                String v = e.getValue().trim();
                boolean relevant = k.toLowerCase().contains("timeout") || k.equals("maximumBodySize") || k.equals("maximumAttachmentSize");
                if (relevant && !v.isEmpty() && !IFlowArtifact.isExternalizedOrDynamic(v)) hard.add(k + "=" + v);
            }
            if (!hard.isEmpty()) {
                out.report(ad.label(), ad.label() + " has fixed " + String.join(", ", hard) + ".",
                        "Externalize timeouts and maximum message sizes to avoid transports for production tuning.");
            }
        }
    }

    private static void noParameters(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        if (a.getIflwXml() != null && !a.getIflwXml().contains("{{")) {
            out.report("iFlow", "The iFlow does not use any externalized parameter.",
                    "Externalize all values that change between DEV/REG/PRD (hosts, URLs, e-mail addresses, credentials, timeouts).");
        }
    }

    static String abbreviate(String v) {
        return v.length() > 60 ? v.substring(0, 57) + "..." : v;
    }
}
