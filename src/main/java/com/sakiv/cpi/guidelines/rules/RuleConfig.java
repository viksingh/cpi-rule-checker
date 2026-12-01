package com.sakiv.cpi.guidelines.rules;

import com.sakiv.cpi.guidelines.model.Severity;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Rule configuration. Defaults come from {@code /default-rules.properties}; a user file can override:
 * <pre>
 *   rule.IFL-NAM-002.enabled = false
 *   rule.IFL-SEC-001.severity = ERROR
 *   naming.iflow.pattern = ^.+ to .+ .+$
 * </pre>
 */
public class RuleConfig {

    private final Properties props = new Properties();
    private final Map<String, Pattern> patternCache = new ConcurrentHashMap<>();

    public static RuleConfig defaults() {
        RuleConfig c = new RuleConfig();
        try (InputStream in = RuleConfig.class.getResourceAsStream("/default-rules.properties")) {
            if (in != null) c.props.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load default-rules.properties", e);
        }
        return c;
    }

    public RuleConfig overrideWith(Path file) throws IOException {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Properties p = new Properties();
            p.load(r);
            props.putAll(p);
        }
        patternCache.clear();
        return this;
    }

    public void set(String key, String value) {
        props.setProperty(key, value);
        patternCache.remove(key);
    }

    public boolean isEnabled(Rule rule) {
        return Boolean.parseBoolean(props.getProperty("rule." + rule.id() + ".enabled", "true"));
    }

    public Severity severity(Rule rule) {
        String s = props.getProperty("rule." + rule.id() + ".severity");
        return s == null || s.isBlank() ? rule.defaultSeverity() : Severity.parse(s);
    }

    public String get(String key, String def) {
        String v = props.getProperty(key);
        return v == null ? def : v.trim();
    }

    public int getInt(String key, int def) {
        try {
            return Integer.parseInt(get(key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public List<String> getList(String key, String def) {
        return java.util.Arrays.stream(get(key, def).split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public Pattern pattern(String key, String def) {
        return patternCache.computeIfAbsent(key, k -> Pattern.compile(get(k, def)));
    }
}
