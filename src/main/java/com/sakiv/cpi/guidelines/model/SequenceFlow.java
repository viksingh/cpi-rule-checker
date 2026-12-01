package com.sakiv.cpi.guidelines.model;

public record SequenceFlow(String id, String name, String sourceRef, String targetRef, String condition, String processId) {
}
