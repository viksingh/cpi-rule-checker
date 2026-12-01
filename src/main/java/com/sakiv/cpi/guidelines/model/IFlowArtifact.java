package com.sakiv.cpi.guidelines.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Everything the rules need to know about one integration flow bundle. */
public class IFlowArtifact {

    private static final Pattern PARAM_ONLY = Pattern.compile("^\\s*\\{\\{([^}]+)}}\\s*$");
    private static final Pattern PARAM_ANY = Pattern.compile("\\{\\{([^}]+)}}");

    private String sourcePath;
    private String id;
    private String name;
    private String version;
    private String packageName;
    private String iflwPath;
    private String iflwXml;

    private Map<String, String> collaborationProps = new LinkedHashMap<>();
    private final List<Participant> participants = new ArrayList<>();
    private final List<Adapter> adapters = new ArrayList<>();
    private final List<ProcessModel> processes = new ArrayList<>();
    private final Map<String, Bounds> shapes = new LinkedHashMap<>();

    /** zip path -> content for scripts (groovy, gsh, js). */
    private final Map<String, String> scripts = new LinkedHashMap<>();
    /** zip paths of mapping resources (mmap, xsl, xslt, opmap). */
    private final List<String> mappingFiles = new ArrayList<>();
    /** zip path -> text content of mapping resources (used to find script UDF references). */
    private final Map<String, String> mappingContents = new LinkedHashMap<>();
    /** zip path -> text content of schema resources (xsd, wsdl, edmx). */
    private final Map<String, String> schemaContents = new LinkedHashMap<>();
    /** all zip paths in the bundle. */
    private final List<String> allFiles = new ArrayList<>();
    private Properties parameters = new Properties();

    // ---- convenience -------------------------------------------------------------------------

    public String displayName() {
        return name != null && !name.isBlank() ? name : (id != null ? id : sourcePath);
    }

    public Stream<FlowStep> allSteps() {
        return processes.stream().flatMap(p -> Stream.concat(
                p.getSteps().stream(),
                p.getExceptionSubprocesses().stream().flatMap(e -> e.steps().stream())));
    }

    public Optional<ProcessModel> processOf(String stepId) {
        return processes.stream().filter(p -> p.getSteps().stream().anyMatch(s -> s.id().equals(stepId))
                || p.getExceptionSubprocesses().stream().anyMatch(e -> e.steps().stream().anyMatch(s -> s.id().equals(stepId))))
                .findFirst();
    }

    public Optional<Participant> poolOfProcess(String processId) {
        return participants.stream().filter(p -> processId.equals(p.processRef())).findFirst();
    }

    /** True if the value is externalized ({{param}}) or dynamic (${header/property...}). */
    public static boolean isExternalizedOrDynamic(String value) {
        return value != null && (value.contains("{{") || value.contains("${"));
    }

    /**
     * Resolve a value that is fully externalized ({{name}}) using parameters.prop. Values that are
     * not externalized, or whose parameter has no stored value, are returned unchanged.
     */
    public String resolve(String value) {
        if (value == null) return "";
        Matcher m = PARAM_ONLY.matcher(value);
        if (m.matches()) {
            String v = parameters.getProperty(m.group(1).trim());
            if (v != null && !v.isBlank()) return v;
        }
        return value;
    }

    /** Names of all {{parameters}} referenced from the .iflw. */
    public List<String> externalizedParameterNames() {
        List<String> names = new ArrayList<>();
        if (iflwXml == null) return names;
        Matcher m = PARAM_ANY.matcher(iflwXml);
        while (m.find()) {
            String n = m.group(1).trim();
            if (!names.contains(n)) names.add(n);
        }
        for (String k : parameters.stringPropertyNames()) {
            if (!names.contains(k)) names.add(k);
        }
        return names;
    }

    // ---- getters / setters ------------------------------------------------------------------

    public String getSourcePath() { return sourcePath; }
    public void setSourcePath(String sourcePath) { this.sourcePath = sourcePath; }
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public String getPackageName() { return packageName; }
    public void setPackageName(String packageName) { this.packageName = packageName; }
    public String getIflwPath() { return iflwPath; }
    public void setIflwPath(String iflwPath) { this.iflwPath = iflwPath; }
    public String getIflwXml() { return iflwXml; }
    public void setIflwXml(String iflwXml) { this.iflwXml = iflwXml; }
    public Map<String, String> getCollaborationProps() { return collaborationProps; }
    public void setCollaborationProps(Map<String, String> p) { this.collaborationProps = p; }
    public List<Participant> getParticipants() { return participants; }
    public List<Adapter> getAdapters() { return adapters; }
    public List<ProcessModel> getProcesses() { return processes; }
    public Map<String, Bounds> getShapes() { return shapes; }
    public Map<String, String> getScripts() { return scripts; }
    public List<String> getMappingFiles() { return mappingFiles; }
    public Map<String, String> getMappingContents() { return mappingContents; }
    public Map<String, String> getSchemaContents() { return schemaContents; }
    public List<String> getAllFiles() { return allFiles; }
    public Properties getParameters() { return parameters; }
    public void setParameters(Properties parameters) { this.parameters = parameters; }
}
