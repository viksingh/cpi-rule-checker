package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.FlowStep;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses the table-valued properties SAP stores as XML fragments (e.g. headerTable, propertyTable). */
final class TableValue {

    private static final Pattern ROW = Pattern.compile("<row>(.*?)</row>", Pattern.DOTALL);
    private static final Pattern CELL = Pattern.compile("<cell(?:\\s+id=['\"]([^'\"]*)['\"])?\\s*>(.*?)</cell>", Pattern.DOTALL);
    private static final Pattern LEGACY = Pattern.compile("(\\w+):=:(.*?):(?:;|$)");

    private TableValue() {
    }

    /** Rows of a table; cells keyed by id (or by position "0","1",... when ids are absent). */
    static List<Map<String, String>> rows(String xml) {
        List<Map<String, String>> rows = new ArrayList<>();
        if (xml == null || xml.isBlank()) return rows;
        Matcher r = ROW.matcher(xml);
        while (r.find()) {
            Map<String, String> row = new LinkedHashMap<>();
            Matcher c = CELL.matcher(r.group(1));
            int i = 0;
            while (c.find()) {
                String key = c.group(1) != null ? c.group(1) : String.valueOf(i);
                row.put(key, unescape(c.group(2)));
                i++;
            }
            rows.add(row);
        }
        return rows;
    }

    /** Header/property definitions of a Content Modifier (current table format and legacy header_N format). */
    static List<Map<String, String>> contentModifierEntries(FlowStep s, boolean headers) {
        List<Map<String, String>> out = new ArrayList<>(rows(s.prop(headers ? "headerTable" : "propertyTable")));
        String prefix = headers ? "HEADER_" : "property_";
        s.props().forEach((k, v) -> {
            if (k.startsWith(prefix) || k.startsWith(prefix.toLowerCase())) {
                Map<String, String> row = new LinkedHashMap<>();
                Matcher m = LEGACY.matcher(v);
                while (m.find()) row.put(m.group(1), m.group(2));
                out.add(row);
            }
        });
        return out;
    }

    private static String unescape(String s) {
        return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&");
    }
}
