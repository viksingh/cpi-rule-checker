package com.sakiv.cpi.guidelines.model;

import java.util.Map;

/** A communication channel (bpmn2:messageFlow) between a participant and the integration process. */
public record Adapter(
        String id,
        String name,
        String componentType,
        String direction,
        String sourceRef,
        String targetRef,
        String cmdVariantUri,
        Map<String, String> props) {

    public String prop(String key) {
        String v = props.get(key);
        return v == null ? "" : v;
    }

    public boolean isSender() { return "Sender".equalsIgnoreCase(direction); }
    public boolean isReceiver() { return "Receiver".equalsIgnoreCase(direction); }

    public boolean isType(String... types) {
        for (String t : types) {
            if (t.equalsIgnoreCase(componentType)) return true;
        }
        return false;
    }

    /** Adapter vendor taken from cmdVariantUri (vendor::X) or derived from the "sap:" cname prefix. */
    public String vendor() {
        if (cmdVariantUri == null) return "";
        int i = cmdVariantUri.indexOf("vendor::");
        if (i >= 0) {
            int end = cmdVariantUri.indexOf('/', i);
            return cmdVariantUri.substring(i + 8, end < 0 ? cmdVariantUri.length() : end);
        }
        return cmdVariantUri.contains("cname::sap:") ? "SAP" : "";
    }

    public String label() {
        return "Channel '" + (name == null || name.isBlank() ? "(unnamed)" : name) + "' (" + componentType + " " + direction + ") [" + id + "]";
    }
}
