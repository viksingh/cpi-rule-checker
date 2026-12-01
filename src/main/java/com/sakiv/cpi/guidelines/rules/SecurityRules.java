package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.Adapter;
import com.sakiv.cpi.guidelines.model.IFlowArtifact;
import com.sakiv.cpi.guidelines.model.Severity;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.sakiv.cpi.guidelines.rules.LambdaRule.rule;

/** Authentication, transport security and connectivity (sections 3.2, 4.4.2, 4.14). */
final class SecurityRules {

    static final List<String> ADDRESS_KEYS = List.of("address", "Address", "httpAddressWithoutQuery", "host", "url", "endpointUrl");
    static final List<String> LOCATION_KEYS = List.of("locationID", "location_id", "scc_location_id", "LocationID");
    private static final List<String> AUTH_KEYS = List.of("authenticationMethod", "authentication", "auth", "authenticationType", "AuthenticationType");
    private static final Pattern HARDCODED_SECRET = Pattern.compile(
            "(?i)\\b(password|passwd|pwd|client_?secret|api_?key|secret)\\b\\s*[:=]+\\s*[\"']([^\"'$\\s]{4,})[\"']");

    private SecurityRules() {
    }

    static List<IFlowRule> all() {
        return List.of(
                rule("IFL-SEC-001", Severity.WARNING, "4.4.2 Participants / 4.14 Security Setup",
                        "Avoid Basic authentication (prefer client certificate, then OAuth 2.0)", SecurityRules::basicAuth),
                rule("IFL-SEC-002", Severity.ERROR, "4.14 Security Setup",
                        "Integration traffic must be secured via SSL", SecurityRules::plainHttp),
                rule("IFL-SEC-003", Severity.WARNING, "4.14 Security Setup (SAP Note 2510236)",
                        "Cloud Connector calls must use http:// (tunnel is already secured)", SecurityRules::httpsViaScc),
                rule("IFL-SEC-004", Severity.WARNING, "3.2 Environment Segregation via Cloud Connector",
                        "On-Premise connections must specify the Cloud Connector Location ID", SecurityRules::locationId),
                rule("IFL-SEC-005", Severity.WARNING, "4.14 / 4.14.1 Client Certificate-Based Authentication",
                        "Certificates must not be imported directly into the iFlow", SecurityRules::certificates),
                rule("IFL-SEC-006", Severity.ERROR, "4.14 Security Setup",
                        "No hard-coded credentials in scripts", SecurityRules::hardcodedSecrets),
                rule("IFL-SEC-007", Severity.WARNING, "4.4.2 Participants",
                        "Inbound (sender) channels must require authentication", SecurityRules::senderWithoutAuth),
                rule("IFL-ADP-001", Severity.INFO, "2.6.4 Custom Adapter Development",
                        "Non-SAP / custom adapters require Integration Architect approval", SecurityRules::customAdapter));
    }

    private static void basicAuth(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (Adapter ad : a.getAdapters()) {
            for (String k : AUTH_KEYS) {
                String raw = ad.prop(k);
                String v = a.resolve(raw).trim().toLowerCase(Locale.ROOT);
                if (v.equals("basic") || v.equals("basicauthentication") || v.equals("user_password") || v.equals("loginplain") || v.equals("plain")) {
                    out.report(ad.label(), ad.label() + " uses Basic/user-password authentication (" + k + "=" + raw
                                    + (raw.equals(a.resolve(raw)) ? "" : " -> " + a.resolve(raw)) + ").",
                            "Prefer client-certificate authentication, then OAuth 2.0; use Basic only if the system supports nothing else.");
                    break;
                }
            }
        }
    }

    private static boolean viaCloudConnector(IFlowArtifact a, Adapter ad) {
        String p = a.resolve(ad.prop("proxyType")).trim().toLowerCase(Locale.ROOT);
        return p.equals("sapcc") || p.contains("onpremise") || p.contains("on-premise") || p.equals("on_premise");
    }

    private static void plainHttp(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (Adapter ad : a.getAdapters()) {
            if (!ad.isReceiver() || viaCloudConnector(a, ad)) continue;
            for (String k : ADDRESS_KEYS) {
                String v = a.resolve(ad.prop(k)).trim();
                if (v.toLowerCase(Locale.ROOT).startsWith("http://")) {
                    out.report(ad.label(), ad.label() + " calls '" + v + "' over plain HTTP via the Internet.",
                            "Use https:// for Internet connections (plain http is only allowed through the Cloud Connector).");
                }
            }
        }
    }

    private static void httpsViaScc(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (Adapter ad : a.getAdapters()) {
            if (!ad.isReceiver() || !viaCloudConnector(a, ad)) continue;
            for (String k : ADDRESS_KEYS) {
                String v = a.resolve(ad.prop(k)).trim();
                if (v.toLowerCase(Locale.ROOT).startsWith("https://")) {
                    out.report(ad.label(), ad.label() + " uses https:// through the Cloud Connector ('" + v + "').",
                            "Use http:// with the virtual host for SCC connections (SAP Note 2510236); TLS is provided by the tunnel.");
                }
            }
        }
    }

    private static void locationId(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (Adapter ad : a.getAdapters()) {
            if (!viaCloudConnector(a, ad)) continue;
            boolean has = LOCATION_KEYS.stream().anyMatch(k -> !ad.prop(k).isBlank());
            if (!has) {
                out.report(ad.label(), ad.label() + " connects On-Premise without a Location ID.",
                        "Set the Location ID (externalized) so the call is routed to the correct Cloud Connector for each tenant.");
            }
        }
    }

    private static void certificates(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (String f : a.getAllFiles()) {
            String l = f.toLowerCase(Locale.ROOT);
            if (l.matches(".*\\.(cer|crt|pem|der|p12|pfx|jks|keystore|key|p7b)$")) {
                out.report(f, "Certificate/key file '" + f + "' is packaged inside the iFlow.",
                        "Maintain certificates centrally in the tenant Keystore / BTP service keys, not per iFlow.");
            }
        }
        for (Adapter ad : a.getAdapters()) {
            if (!ad.isSender()) continue;
            String auth = a.resolve(ad.prop("senderAuthType")).trim();
            boolean certTable = TableValue.rows(ad.prop("clientCertificates")).stream()
                    .anyMatch(r -> r.values().stream().anyMatch(v -> !v.isBlank()));
            if (auth.equalsIgnoreCase("ClientCertificate") && certTable) {
                out.report(ad.label(), ad.label() + " maps client certificates (Subject/Issuer DN) directly in the iFlow.",
                        "Use role-based authentication and assign the certificate to a BTP service key of the Process Integration Runtime.");
            }
        }
    }

    private static void hardcodedSecrets(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (Map.Entry<String, String> s : a.getScripts().entrySet()) {
            Matcher m = HARDCODED_SECRET.matcher(s.getValue());
            while (m.find()) {
                int line = s.getValue().substring(0, m.start()).split("\n", -1).length;
                out.report(s.getKey() + ":" + line, "Script assigns a literal value to '" + m.group(1) + "'.",
                        "Store secrets as Security Material (User Credentials / Secure Parameter) and read them via SecureStoreService.");
            }
        }
    }

    private static void senderWithoutAuth(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (Adapter ad : a.getAdapters()) {
            if (!ad.isSender() || !ad.props().containsKey("senderAuthType")) continue;
            String v = a.resolve(ad.prop("senderAuthType")).trim();
            if (v.equalsIgnoreCase("None")) {
                out.report(ad.label(), ad.label() + " accepts unauthenticated inbound calls (senderAuthType=None).",
                        "Require client-certificate or role-based (OAuth 2.0 / Basic via service key) authentication.");
            }
        }
    }

    private static void customAdapter(IFlowArtifact a, RuleConfig cfg, IFlowRule.Reporter out) {
        for (Adapter ad : a.getAdapters()) {
            String vendor = ad.vendor();
            if (!vendor.isBlank() && !vendor.equalsIgnoreCase("SAP")) {
                out.report(ad.label(), ad.label() + " uses a non-SAP adapter (vendor '" + vendor + "').",
                        "Confirm no SAP standard adapter or Open Connector fits and that the Integration Architect approved it.");
            }
        }
    }
}
