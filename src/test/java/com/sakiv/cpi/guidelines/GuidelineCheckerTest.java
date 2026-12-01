package com.sakiv.cpi.guidelines;

import com.sakiv.cpi.guidelines.model.Finding;
import com.sakiv.cpi.guidelines.model.Severity;
import com.sakiv.cpi.guidelines.rules.RuleConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.sakiv.cpi.guidelines.IflwBuilder.inner;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuidelineCheckerTest {

    @TempDir
    Path tmp;

    // ------------------------------------------------------------------------------------------
    // fixtures
    // ------------------------------------------------------------------------------------------

    static IflwBuilder compliantFlow() {
        String logScript = """
                import com.sap.gateway.ip.core.customdev.util.Message

                // Logs the payload as MPL attachment when the externalized switch EnablePayloadLogging is 'true'.
                def Message processData(Message message) {
                    // read the switch set from the externalized parameter
                    def enabled = message.getProperty('EnablePayloadLogging')
                    if ('true'.equalsIgnoreCase(enabled as String)) {
                        def body = message.getBody(java.io.Reader)
                        messageLog?.addAttachmentAsString('Payload', body.text, 'text/xml')
                    }
                    return message
                }
                """;
        return new IflwBuilder()
                .name("S4HANA to SuccessFactors Replicate Employee").version("1.0.0")
                .participant("Participant_S", "S4HANA", "EndpointSender", null, 0, 100, 100, 140)
                .participant("Participant_P", "Integration Process", "IntegrationProcess", "Process_1", 200, 50, 900, 400)
                .participant("Participant_R", "SuccessFactors_EC", "EndpointRecevier", null, 1200, 100, 100, 140)
                .participant("Participant_A", "AlertNotification", "EndpointRecevier", null, 1200, 300, 100, 140)
                .adapter("MessageFlow_1", "EmployeeReplication_HTTPS_Sender", "sap:HTTPS", "Sender", "Participant_S", "StartEvent_1",
                        "urlPath", "/v1/EmployeeReplication", "senderAuthType", "RoleBased", "userRole", "ESBMessaging.send",
                        "maximumBodySize", "{{MaxBodySizeMB}}")
                .adapter("MessageFlow_2", "EmployeeUpsert_HTTP_Receiver", "sap:HTTP", "Receiver", "Call_1", "Participant_R",
                        "httpAddressWithoutQuery", "{{SF_Address}}", "authenticationMethod", "{{SF_Authentication}}",
                        "credentialName", "{{SF_Credential}}", "proxyType", "default", "httpRequestTimeout", "{{SF_Timeout}}")
                .adapter("MessageFlow_3", "ErrorAlert_ProcessDirect_Receiver", "ProcessDirect", "Receiver", "Send_1", "Participant_A",
                        "address", "/alerting/notify")
                .process("Process_1", "Replicate Employee", false)
                .step("startEvent", "StartEvent_1", "Start", "MessageStartEvent", "StartEvent", 250, 120)
                .step("callActivity", "CM_1", "Set SAP_ApplicationID", "Enricher", "Enricher", 350, 100,
                        "headerTable", "<row><cell id='Action'>Create</cell><cell id='Type'>xpath</cell><cell id='Value'>/Employee/Id</cell>"
                                + "<cell id='Default'></cell><cell id='Name'>SAP_ApplicationID</cell></row>",
                        "propertyTable", "<row><cell id='Action'>Create</cell><cell id='Type'>constant</cell><cell id='Value'>{{EnablePayloadLogging}}</cell>"
                                + "<cell id='Default'></cell><cell id='Name'>EnablePayloadLogging</cell></row>")
                .step("callActivity", "Script_1", "Log Inbound Payload", "GroovyScript", "Script", 500, 100,
                        "subActivityType", "GroovyScript", "script", "LogPayload.groovy", "scriptBundleId", "")
                .step("callActivity", "Map_1", "Map Employee", "MessageMapping", "Mapping", 650, 100,
                        "mappingname", "EmployeeReplicateRequest_to_EmployeeUpsertRequest",
                        "mappinguri", "dir://mmap/src/main/resources/mapping/EmployeeReplicateRequest_to_EmployeeUpsertRequest.mmap")
                .step("serviceTask", "Call_1", "Upsert Employee", "ExternalCall", "ExternalCall", 800, 100)
                .step("endEvent", "EndEvent_1", "End", "MessageEndEvent", "EndEvent", 950, 120)
                .flow("SF_1", "StartEvent_1", "CM_1").flow("SF_2", "CM_1", "Script_1").flow("SF_3", "Script_1", "Map_1")
                .flow("SF_4", "Map_1", "Call_1").flow("SF_5", "Call_1", "EndEvent_1")
                .exceptionSubprocess("SubProcess_1", "Handle Replication Errors",
                        inner("startEvent", "ErrStart_1", "Error Start", "ErrorStartEvent", "StartErrorEvent"),
                        inner("serviceTask", "Send_1", "Notify Alerting iFlow", "Send", "Send"),
                        inner("endEvent", "ErrEnd_1", "Error End", "ErrorEndEvent", "EndErrorEvent"))
                .param("SF_Address", "https://api.successfactors.example/odata/v2")
                .param("SF_Authentication", "OAuth2 Client Credentials")
                .param("SF_Credential", "OAUTH_SFEC_companyid")
                .param("SF_Timeout", "60000")
                .param("MaxBodySizeMB", "40")
                .param("EnablePayloadLogging", "false")
                .file("src/main/resources/script/LogPayload.groovy", logScript)
                .file("src/main/resources/mapping/EmployeeReplicateRequest_to_EmployeeUpsertRequest.mmap", "<mapping/>");
    }

    static IflwBuilder nonCompliantFlow() {
        String badScript = """
                import com.sap.gateway.ip.core.customdev.util.Message
                import groovy.transform.Field
                @Field String cache = ''
                def Message processData(Message message) {
                def body = message.getBody(java.lang.String)
                def xml = new XmlSlurper().parseText(body)
                def password = "Sup3rSecret!"
                def a = 1
                def b = 2
                def c = 3
                def d = 4
                def e = 5
                def f = 6
                def g = 7
                def h = 8
                message.setBody(xml.toString())
                return message
                }
                """;
        IflwBuilder b = new IflwBuilder()
                .name("MyFlow").version("0.1.0")
                .participant("Participant_S", "Sender", "EndpointSender", null, 1200, 100, 100, 140)
                .participant("Participant_P", "Integration Process", "IntegrationProcess", "Process_1", 200, 50, 900, 400)
                .participant("Participant_R", "Receiver1", "EndpointRecevier", null, 500, 600, 100, 140)
                .adapter("MessageFlow_1", "HTTPS", "sap:HTTPS", "Sender", "Participant_S", "Timer_1",
                        "urlPath", "/myflow", "senderAuthType", "ClientCertificate",
                        "clientCertificates", "<row><cell id='clientCertificate.subjectDN'>CN=partner</cell><cell id='clientCertificate.issuerDN'>CN=ca</cell></row>")
                .adapter("MessageFlow_2", "HTTP", "sap:HTTP", "Receiver", "Call_1", "Participant_R",
                        "httpAddressWithoutQuery", "http://myhost.example.com/api", "authenticationMethod", "Basic",
                        "credentialName", "MY_CRED", "proxyType", "default", "httpRequestTimeout", "60000")
                .process("Process_1", "Integration Process", false)
                .step("startEvent", "Timer_1", "Start Timer 1", "intermediatetimer", "StartTimerEvent", 250, 120,
                        "scheduleKey", "<row><cell>triggerType</cell><cell>simple</cell></row><row><cell>schedule1</cell><cell>fireNow=true</cell></row>")
                .step("callActivity", "DS_1", "Write 1", "put", "DBstorage", 350, 100,
                        "operation", "put", "visibility", "global", "expire", "", "encrypt", "false", "storageName", "Orders")
                .step("callActivity", "Var_1", "Write Variables 1", "Variables", "Variables", 500, 100,
                        "visibility", "local", "expire", "90",
                        "variable", "<row><cell>LastRun</cell><cell></cell><cell>expression</cell><cell>${date:now}</cell><cell>global</cell></row>")
                .step("callActivity", "Script_1", "Groovy Script 1", "GroovyScript", "Script", 650, 100,
                        "subActivityType", "GroovyScript", "script", "script1.groovy", "scriptBundleId", "")
                .step("callActivity", "CM_1", "Content Modifier 1", "Enricher", "Enricher", 800, 100,
                        "headerTable", "<row><cell id='Action'>Create</cell><cell id='Type'>expression</cell><cell id='Value'>${in.body}</cell>"
                                + "<cell id='Default'></cell><cell id='Name'>Payload</cell></row>")
                .step("callActivity", "Map_1", "Message Mapping 1", "MessageMapping", "Mapping", 950, 100, "mappingname", "MM1")
                .step("callActivity", "Map_2", "XSLT Mapping 1", "XSLTMapping", "Mapping", 1100, 100, "mappingoutputformat", "String")
                .step("serviceTask", "Call_1", "Request Reply 1", "ExternalCall", "ExternalCall", 1250, 100)
                .step("endEvent", "EndEvent_1", "End", "MessageEndEvent", "EndEvent", 300, 300)
                .flow("SF_1", "Timer_1", "DS_1").flow("SF_2", "DS_1", "Var_1").flow("SF_3", "Var_1", "Script_1")
                .flow("SF_4", "Script_1", "CM_1").flow("SF_5", "CM_1", "Map_1").flow("SF_6", "Map_1", "Map_2")
                .flow("SF_7", "Map_2", "Call_1").flow("SF_8", "Call_1", "EndEvent_1");
        for (int i = 2; i <= 5; i++) {
            b.step("callActivity", "CMx_" + i, "Content Modifier " + i, "Enricher", "Enricher", 200 + i * 150, 250);
        }
        return b.file("src/main/resources/script/script1.groovy", badScript)
                .file("src/main/resources/script/TestHelper.groovy", "// helper\nreturn 1\n")
                .file("src/main/resources/cert/partner.cer", "-----BEGIN CERTIFICATE-----");
    }

    private static Set<String> ruleIds(List<Finding> fs) {
        return fs.stream().map(Finding::ruleId).collect(Collectors.toSet());
    }

    private CheckReport check(Path... inputs) throws Exception {
        return new GuidelineChecker(RuleConfig.defaults()).check(List.of(inputs));
    }

    // ------------------------------------------------------------------------------------------
    // tests
    // ------------------------------------------------------------------------------------------

    @Test
    void compliantFlowHasNoErrorsOrWarnings() throws Exception {
        CheckReport r = check(compliantFlow().writeZip(tmp));
        assertEquals(1, r.iflows().size());
        assertEquals("1.0.0", r.iflows().get(0).getVersion());
        List<Finding> serious = r.findings().stream().filter(f -> f.severity() != Severity.INFO).toList();
        assertTrue(serious.isEmpty(), () -> "Unexpected findings:\n" + serious.stream()
                .map(f -> f.ruleId() + " " + f.message()).collect(Collectors.joining("\n")));
    }

    @Test
    void nonCompliantFlowTriggersExpectedRules() throws Exception {
        CheckReport r = check(nonCompliantFlow().writeZip(tmp));
        Set<String> ids = ruleIds(r.findings());
        for (String expected : List.of(
                "IFL-PROC-001", "IFL-EVT-001", "IFL-ERR-001", "IFL-PER-001", "IFL-PER-002", "IFL-PER-003",
                "IFL-SEC-001", "IFL-SEC-002", "IFL-SEC-005", "IFL-SEC-006", "IFL-SCR-002", "IFL-SCR-003", "IFL-SCR-004",
                "IFL-SCR-005", "IFL-EXT-001", "IFL-EXT-002", "IFL-EXT-003", "IFL-NAM-001", "IFL-NAM-002", "IFL-NAM-003",
                "IFL-NAM-004", "IFL-NAM-005", "IFL-NAM-006", "IFL-NAM-008", "IFL-NAM-009", "IFL-LAY-001", "IFL-VER-001",
                "IFL-PRF-006", "IFL-PRF-007", "IFL-PRF-008", "IFL-HDR-001")) {
            assertTrue(ids.contains(expected), "Expected rule " + expected + " to fire; got " + ids);
        }
        long globals = r.findings().stream().filter(f -> f.ruleId().equals("IFL-PER-001")).count();
        assertEquals(2, globals, "global data store + global variable");
    }

    @Test
    void timerRunOnceResolvedFromExternalizedParameter() throws Exception {
        IflwBuilder b = compliantFlow().name("Ariba to S4HANA Poll Invoices")
                .process("Process_2", "Poll Invoices", false)
                .step("startEvent", "Timer_9", "Start Timer", "intermediatetimer", "StartTimerEvent", 250, 600, "scheduleKey", "{{Timer}}")
                .param("Timer", "<row><cell>schedule1</cell><cell>fireNow=true</cell></row>");
        CheckReport r = check(b.writeZip(tmp));
        assertTrue(r.findings().stream().anyMatch(f -> f.ruleId().equals("IFL-EVT-001") && f.message().contains("{{Timer}}")));
    }

    @Test
    void asyncTimerFlowWithXiReceiverAndLeftovers() throws Exception {
        // mirrors a real export: timer settings nested in timerEventDefinition, XI receiver with Basic auth,
        // exception subprocess ending in End Message, and an unused XSD left in the bundle
        String timer = "<bpmn2:startEvent id=\"StartEvent_5\" name=\"Vendor Portal Polling\"><bpmn2:timerEventDefinition id=\"T1\">"
                + "<bpmn2:extensionElements>" + IflwBuilder.prop("scheduleKey", "{{Schedule}}")
                + IflwBuilder.prop("cmdVariantUri", "ctype::FlowstepVariant/cname::intermediatetimer/version::1.4.0")
                + IflwBuilder.prop("activityType", "StartTimerEvent") + "</bpmn2:extensionElements></bpmn2:timerEventDefinition></bpmn2:startEvent>";
        String messageEnd = "<bpmn2:endEvent id=\"ErrEnd_1\" name=\"End 1\"><bpmn2:messageEventDefinition/></bpmn2:endEvent>";
        IflwBuilder b = new IflwBuilder().name("VendorPortal to S4HANA Replicate Skills")
                .participant("Participant_R", "S4HANA", "EndpointRecevier", null, 1200, 100, 100, 140)
                .participant("Participant_P", "Integration Process", "IntegrationProcess", "Process_1", 200, 50, 900, 400)
                .adapter("MessageFlow_21", "EmployeeSkill_XI_Receiver", "sap:XI", "Receiver", "EndEvent_2", "Participant_R",
                        "Address", "http://ecd.example.corp:44300/sap/xi/engine?type=receiver", "AuthenticationType", "BasicAuthentication",
                        "BasicAuthCredentialName", "S4_CREDENTIALS_ECD110", "proxyType", "sapcc", "location_id", "{{Location}}")
                .process("Process_1", "Replicate Skills", false)
                .raw(timer)
                .step("endEvent", "EndEvent_2", "End", "MessageEndEvent", "EndEvent", 950, 120)
                .flow("SF_1", "StartEvent_5", "EndEvent_2")
                .exceptionSubprocess("SubProcess_1", "Handle Skill Replication Errors",
                        inner("startEvent", "ErrStart_1", "Error Start", "ErrorStartEvent", "StartErrorEvent"),
                        inner("callActivity", "CM_9", "Collect Error Details", "Enricher", "Enricher", "wrapContent", "${exception.message}"),
                        messageEnd)
                .param("Schedule", "<row><cell>schedule1</cell><cell>fireNow=true</cell></row>")
                .param("Location", "CC_DEV")
                .file("src/main/resources/xsd/Unused.xsd", "<xs:schema xmlns:xs=\"http://www.w3.org/2001/XMLSchema\"/>");
        CheckReport r = check(b.writeZip(tmp));
        Set<String> ids = ruleIds(r.findings());
        for (String expected : List.of("IFL-EVT-001", "IFL-ERR-005", "IFL-ERR-006", "IFL-RES-001", "IFL-SEC-001", "IFL-EXT-001")) {
            assertTrue(ids.contains(expected), "Expected rule " + expected + " to fire; got " + ids);
        }
        assertTrue(r.findings().stream().anyMatch(f -> f.ruleId().equals("IFL-EXT-001") && f.message().contains("BasicAuthCredentialName")));
    }

    @Test
    void readsIntegrationPackageExport() throws Exception {
        String json = "{\"resources\":[{\"id\":\"pkg1\",\"resourceType\":\"ContentPackage\",\"name\":\"HRPackage\",\"displayName\":\"HR Employees\",\"semanticVersion\":\"1.0.0\"},"
                + "{\"id\":\"abc\",\"resourceType\":\"IFlow\",\"name\":\"MyFlow\",\"displayName\":\"MyFlow\"},"
                + "{\"id\":\"vm1\",\"resourceType\":\"ValueMapping\",\"name\":\"Currency Codes\",\"displayName\":\"Currency Codes\"}]}";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            z.putNextEntry(new ZipEntry("resources.cnt"));
            z.write(Base64.getEncoder().encode(json.getBytes(StandardCharsets.UTF_8)));
            z.putNextEntry(new ZipEntry("abc_content"));
            z.write(nonCompliantFlow().zipBytes());
            z.putNextEntry(new ZipEntry("ExportInformation.info"));
            z.write("Name= HR Employees".getBytes(StandardCharsets.UTF_8));
        }
        Path pkg = tmp.resolve("package.zip");
        Files.write(pkg, bos.toByteArray());

        CheckReport r = check(pkg);
        assertEquals(1, r.packages().size());
        assertEquals("HR Employees", r.packages().get(0).getName());
        assertEquals(1, r.iflows().size());
        assertEquals("HR Employees", r.iflows().get(0).getPackageName());
        Set<String> ids = ruleIds(r.findings());
        assertTrue(ids.contains("PKG-NAM-001"), "package name should violate the '<Company> ...' convention");
        assertTrue(ids.contains("PKG-NAM-002"), "value mapping name should violate 'VM ...' convention");
    }

    @Test
    void readsZipOfZipsAndFlagsDuplicateScripts() throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            z.putNextEntry(new ZipEntry("one.zip"));
            z.write(compliantFlow().zipBytes());
            z.putNextEntry(new ZipEntry("nested/two.zip"));
            z.write(compliantFlow().name("S4HANA to Ariba Replicate Supplier").zipBytes());
        }
        Path all = tmp.resolve("all.zip");
        Files.write(all, bos.toByteArray());
        CheckReport r = check(all);
        assertEquals(2, r.iflows().size());
        assertTrue(ruleIds(r.findings()).contains("IFL-SCR-006"), "identical LogPayload.groovy in two iFlows");
    }

    @Test
    void configCanDisableRulesAndChangeSeverity() throws Exception {
        Path zip = nonCompliantFlow().writeZip(tmp);
        Path cfgFile = tmp.resolve("rules.properties");
        Files.writeString(cfgFile, "rule.IFL-NAM-002.enabled=false\nrule.IFL-SEC-001.severity=ERROR\n");
        RuleConfig cfg = RuleConfig.defaults().overrideWith(cfgFile);
        CheckReport r = new GuidelineChecker(cfg).check(List.of(zip));
        assertFalse(ruleIds(r.findings()).contains("IFL-NAM-002"));
        assertTrue(r.findings().stream().anyMatch(f -> f.ruleId().equals("IFL-SEC-001") && f.severity() == Severity.ERROR));
    }

    @Test
    void cliWritesReportsAndReturnsExitCode() throws Exception {
        Path bad = nonCompliantFlow().writeZip(tmp);
        Path out = tmp.resolve("out");
        int code = GuidelineCheckerCli.run(new String[]{"-f", "html,json,csv", "-o", out.toString(), bad.toString()});
        assertEquals(1, code, "errors present -> exit code 1");
        assertTrue(Files.readString(out.resolve("guideline-report.html")).contains("IFL-ERR-001"));
        assertTrue(Files.readString(out.resolve("guideline-report.json")).contains("\"ruleId\": \"IFL-ERR-001\""));
        assertTrue(Files.readString(out.resolve("guideline-report.csv")).contains("IFL-ERR-001"));

        Path good = compliantFlow().writeZip(tmp);
        assertEquals(0, GuidelineCheckerCli.run(new String[]{"-f", "json", "-o", out.toString(), good.toString()}));
    }
}
