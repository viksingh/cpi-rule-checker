package com.sakiv.cpi.guidelines.report;

import com.sakiv.cpi.guidelines.CheckReport;
import com.sakiv.cpi.guidelines.model.Finding;

/** CSV export of all findings (opens directly in Excel). */
public final class CsvReport {

    private CsvReport() {
    }

    public static String render(CheckReport r) {
        StringBuilder b = new StringBuilder("﻿");
        b.append("Package,iFlow,iFlow ID,Severity,Rule ID,Guideline Section,Rule,Location,Message,Recommendation\r\n");
        for (Finding f : r.findings()) {
            b.append(c(f.packageName())).append(',').append(c(f.artifactName())).append(',').append(c(f.artifactId())).append(',')
                    .append(c(f.severity().name())).append(',').append(c(f.ruleId())).append(',').append(c(f.section())).append(',')
                    .append(c(f.ruleTitle())).append(',').append(c(f.location())).append(',').append(c(f.message())).append(',')
                    .append(c(f.recommendation())).append("\r\n");
        }
        return b.toString();
    }

    private static String c(String s) {
        if (s == null) return "";
        String v = s;
        // neutralise spreadsheet formula injection
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) v = "'" + v;
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
