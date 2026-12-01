package com.sakiv.cpi.guidelines.model;

import java.util.Map;

/**
 * A BPMN flow element inside an integration process (step, gateway or event).
 *
 * @param bpmnType  local XML element name, e.g. callActivity, serviceTask, exclusiveGateway, startEvent
 * @param cname     component name from cmdVariantUri, e.g. Enricher, GroovyScript, put, ExternalCall
 */
public record FlowStep(
        String id,
        String name,
        String bpmnType,
        String cname,
        String activityType,
        String subActivityType,
        Map<String, String> props,
        String processId,
        boolean inExceptionSubprocess) {

    public String prop(String key) {
        String v = props.get(key);
        return v == null ? "" : v;
    }

    public boolean isEvent() {
        return bpmnType.endsWith("Event") && !bpmnType.startsWith("intermediate");
    }

    /** True for anything a developer would count as a "flow step" (not start/end events). */
    public boolean isFlowStep() {
        return !isEvent();
    }

    public boolean isTimerStart() {
        return "StartTimerEvent".equals(activityType) || "intermediatetimer".equals(cname);
    }

    /** message, error, escalation, terminate, timer ... (empty when the event has no definition). */
    public String eventDefinition() {
        return prop("_eventDefinition");
    }

    public boolean isScript() { return "Script".equals(activityType); }
    public boolean isMapping() { return "Mapping".equals(activityType); }
    public boolean isContentModifier() { return "Enricher".equals(activityType); }
    public boolean isDataStore() { return "DBstorage".equals(activityType); }
    public boolean isVariables() { return "Variables".equals(activityType); }
    public boolean isSplitter() { return "Splitter".equals(activityType); }

    public boolean isParallelMulticast() {
        return "Multicast".equals(cname) || ("Multicast".equals(activityType) && !"SequentialMulticast".equals(cname));
    }

    public boolean isAggregator() {
        return contains(cname, "aggregat") || contains(activityType, "aggregat");
    }

    public boolean isPersist() {
        return "Persist".equals(cname) || contains(activityType, "persist");
    }

    public String label() {
        return (name == null || name.isBlank() ? "(unnamed)" : name) + " [" + id + "]";
    }

    private static boolean contains(String s, String part) {
        return s != null && s.toLowerCase().contains(part);
    }
}
