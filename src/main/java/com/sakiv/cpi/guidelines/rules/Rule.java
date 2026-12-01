package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.Severity;

/** A single automated check derived from the development guidelines. */
public interface Rule {

    /** Stable id, e.g. IFL-ERR-001. */
    String id();

    /** Short title shown in reports. */
    String title();

    /** Guideline section reference, e.g. "4.11.2 Exception Handling". */
    String section();

    Severity defaultSeverity();
}
