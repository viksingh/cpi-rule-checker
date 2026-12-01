package com.sakiv.cpi.guidelines;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Test helper that writes a minimal but realistic SAP CPI iFlow bundle (.iflw + MANIFEST + resources). */
final class IflwBuilder {

    private final StringBuilder collab = new StringBuilder();
    private final StringBuilder processes = new StringBuilder();
    private final StringBuilder shapes = new StringBuilder();
    private final Map<String, String> files = new LinkedHashMap<>();
    private final List<String> params = new ArrayList<>();
    private String name = "Flow";
    private String version = "1.0.0";
    private StringBuilder current;

    IflwBuilder name(String n) { this.name = n; return this; }
    IflwBuilder version(String v) { this.version = v; return this; }

    IflwBuilder participant(String id, String name, String type, String processRef, int x, int y, int w, int h) {
        collab.append("<bpmn2:participant id=\"").append(id).append("\" ifl:type=\"").append(type).append("\" name=\"")
                .append(esc(name)).append("\"").append(processRef == null ? "" : " processRef=\"" + processRef + "\"").append(">")
                .append("<bpmn2:extensionElements><ifl:property><key>ifl:type</key><value>").append(type)
                .append("</value></ifl:property></bpmn2:extensionElements></bpmn2:participant>");
        shape(id, x, y, w, h);
        return this;
    }

    IflwBuilder adapter(String id, String name, String cname, String direction, String source, String target, String... kv) {
        String type = cname.startsWith("sap:") ? cname.substring(4) : cname;
        collab.append("<bpmn2:messageFlow id=\"").append(id).append("\" name=\"").append(esc(name)).append("\" sourceRef=\"")
                .append(source).append("\" targetRef=\"").append(target).append("\"><bpmn2:extensionElements>")
                .append(prop("ComponentType", type)).append(prop("Name", name)).append(prop("direction", direction))
                .append(prop("cmdVariantUri", "ctype::AdapterVariant/cname::" + cname + "/vendor::SAP/direction::" + direction + "/version::1.0.0"));
        for (int i = 0; i < kv.length; i += 2) collab.append(prop(kv[i], kv[i + 1]));
        collab.append("</bpmn2:extensionElements></bpmn2:messageFlow>");
        return this;
    }

    IflwBuilder process(String id, String name, boolean local) {
        endProcess();
        current = new StringBuilder();
        current.append("<bpmn2:process id=\"").append(id).append("\" name=\"").append(esc(name)).append("\"><bpmn2:extensionElements>")
                .append(prop("cmdVariantUri", "ctype::FlowElementVariant/cname::" + (local ? "LocalIntegrationProcess" : "IntegrationProcess") + "/version::1.2.1"))
                .append(prop("transactionalHandling", local ? "From Calling Process" : "Not Required"))
                .append("</bpmn2:extensionElements>");
        return this;
    }

    IflwBuilder step(String tag, String id, String name, String cname, String activityType, int x, int y, String... kv) {
        current.append("<bpmn2:").append(tag).append(" id=\"").append(id).append("\" name=\"").append(esc(name)).append("\">")
                .append("<bpmn2:extensionElements>")
                .append(prop("cmdVariantUri", "ctype::FlowstepVariant/cname::" + cname + "/version::1.0.0"));
        if (activityType != null) current.append(prop("activityType", activityType));
        for (int i = 0; i < kv.length; i += 2) current.append(prop(kv[i], kv[i + 1]));
        current.append("</bpmn2:extensionElements></bpmn2:").append(tag).append(">");
        shape(id, x, y, 100, 60);
        return this;
    }

    IflwBuilder exceptionSubprocess(String id, String name, String... innerXml) {
        current.append("<bpmn2:subProcess id=\"").append(id).append("\" name=\"").append(esc(name)).append("\"><bpmn2:extensionElements>")
                .append(prop("activityType", "ErrorEventSubProcessTemplate"))
                .append(prop("cmdVariantUri", "ctype::FlowElementVariant/cname::ErrorEventSubProcessTemplate/version::1.1.0"))
                .append("</bpmn2:extensionElements>");
        for (String s : innerXml) current.append(s);
        current.append("</bpmn2:subProcess>");
        return this;
    }

    IflwBuilder raw(String xml) { current.append(xml); return this; }

    IflwBuilder flow(String id, String source, String target) {
        current.append("<bpmn2:sequenceFlow id=\"").append(id).append("\" sourceRef=\"").append(source)
                .append("\" targetRef=\"").append(target).append("\"/>");
        return this;
    }

    IflwBuilder file(String path, String content) { files.put(path, content); return this; }
    IflwBuilder param(String key, String value) { params.add(key.replace(" ", "\\ ") + "=" + value); return this; }

    static String inner(String tag, String id, String name, String cname, String activityType, String... kv) {
        StringBuilder b = new StringBuilder("<bpmn2:" + tag + " id=\"" + id + "\" name=\"" + esc(name) + "\"><bpmn2:extensionElements>");
        b.append(prop("cmdVariantUri", "ctype::FlowstepVariant/cname::" + cname + "/version::1.0.0"));
        if (activityType != null) b.append(prop("activityType", activityType));
        for (int i = 0; i < kv.length; i += 2) b.append(prop(kv[i], kv[i + 1]));
        return b.append("</bpmn2:extensionElements></bpmn2:").append(tag).append(">").toString();
    }

    private void shape(String id, int x, int y, int w, int h) {
        shapes.append("<bpmndi:BPMNShape bpmnElement=\"").append(id).append("\" id=\"BPMNShape_").append(id).append("\">")
                .append("<dc:Bounds height=\"").append(h).append(".0\" width=\"").append(w).append(".0\" x=\"").append(x)
                .append(".0\" y=\"").append(y).append(".0\"/></bpmndi:BPMNShape>");
    }

    private void endProcess() {
        if (current != null) {
            processes.append(current).append("</bpmn2:process>");
            current = null;
        }
    }

    static String prop(String k, String v) {
        return "<ifl:property><key>" + k + "</key><value>" + esc(v) + "</value></ifl:property>";
    }

    static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    String iflw() {
        endProcess();
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><bpmn2:definitions xmlns:bpmn2=\"http://www.omg.org/spec/BPMN/20100524/MODEL\""
                + " xmlns:bpmndi=\"http://www.omg.org/spec/BPMN/20100524/DI\" xmlns:dc=\"http://www.omg.org/spec/DD/20100524/DC\""
                + " xmlns:di=\"http://www.omg.org/spec/DD/20100524/DI\" xmlns:ifl=\"http:///com.sap.ifl.model/Ifl.xsd\" id=\"Definitions_1\">"
                + "<bpmn2:collaboration id=\"Collaboration_1\" name=\"Default Collaboration\"><bpmn2:extensionElements>"
                + prop("cmdVariantUri", "ctype::IFlowVariant/cname::IFlowConfiguration/version::1.2.4")
                + "</bpmn2:extensionElements>" + collab + "</bpmn2:collaboration>" + processes
                + "<bpmndi:BPMNDiagram id=\"BPMNDiagram_1\"><bpmndi:BPMNPlane bpmnElement=\"Collaboration_1\" id=\"BPMNPlane_1\">"
                + shapes + "</bpmndi:BPMNPlane></bpmndi:BPMNDiagram></bpmn2:definitions>";
    }

    byte[] zipBytes() throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            put(z, "META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nBundle-SymbolicName: " + name.replaceAll("\\W", "_")
                    + "; singleton:=true\nBundle-Name: " + name + "\nBundle-Version: " + version + "\nSAP-BundleType: IntegrationFlow\n");
            put(z, "src/main/resources/scenarioflows/integrationflow/" + name.replaceAll("\\W", "_") + ".iflw", iflw());
            put(z, "src/main/resources/parameters.prop", String.join("\n", params) + "\n");
            for (Map.Entry<String, String> e : files.entrySet()) put(z, e.getKey(), e.getValue());
        }
        return bos.toByteArray();
    }

    Path writeZip(Path dir) throws IOException {
        Path p = dir.resolve(name.replaceAll("\\W", "_") + ".zip");
        Files.write(p, zipBytes());
        return p;
    }

    private static void put(ZipOutputStream z, String name, String content) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(content.getBytes(StandardCharsets.UTF_8));
        z.closeEntry();
    }
}
