package com.sakiv.cpi.guidelines.model;

/** Severity of a guideline finding, ordered from most to least severe. */
public enum Severity {
    ERROR, WARNING, INFO;

    public boolean atLeast(Severity other) {
        return this.ordinal() <= other.ordinal();
    }

    public static Severity parse(String s) {
        if (s == null) return null;
        String v = s.trim().toUpperCase();
        if (v.equals("WARN")) v = "WARNING";
        return Severity.valueOf(v);
    }
}
