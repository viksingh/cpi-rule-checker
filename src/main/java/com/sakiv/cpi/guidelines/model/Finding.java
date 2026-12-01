package com.sakiv.cpi.guidelines.model;

/** One guideline violation (or advisory) found in an artifact. */
public record Finding(
        String ruleId,
        Severity severity,
        String section,
        String ruleTitle,
        String packageName,
        String artifactName,
        String artifactId,
        String location,
        String message,
        String recommendation) {
}
