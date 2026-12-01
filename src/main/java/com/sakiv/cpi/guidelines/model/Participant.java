package com.sakiv.cpi.guidelines.model;

/** A BPMN pool: sender/receiver system or the pool that hosts an integration process. */
public record Participant(String id, String name, String type, String processRef) {
    public boolean isSender() { return type != null && type.equalsIgnoreCase("EndpointSender"); }
    /** SAP writes the (misspelled) type "EndpointRecevier"; accept both spellings. */
    public boolean isReceiver() {
        return type != null && (type.equalsIgnoreCase("EndpointRecevier") || type.equalsIgnoreCase("EndpointReceiver"));
    }
    public boolean isProcessPool() { return processRef != null && !processRef.isBlank(); }
}
