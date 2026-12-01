package com.sakiv.cpi.guidelines.model;

import java.util.ArrayList;
import java.util.List;

/** An integration package export (zip with resources.cnt) and the artifacts it lists. */
public class IntegrationPackage {

    /** One artifact entry from resources.cnt. */
    public record Resource(String id, String type, String name, String displayName, String version) {
        public String bestName() {
            return displayName != null && !displayName.isBlank() ? displayName : name;
        }
    }

    private final String sourcePath;
    private String name;
    private String technicalName;
    private String version;
    private final List<Resource> resources = new ArrayList<>();
    private final List<IFlowArtifact> iflows = new ArrayList<>();

    public IntegrationPackage(String sourcePath) {
        this.sourcePath = sourcePath;
    }

    public String getSourcePath() { return sourcePath; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getTechnicalName() { return technicalName; }
    public void setTechnicalName(String technicalName) { this.technicalName = technicalName; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public List<Resource> getResources() { return resources; }
    public List<IFlowArtifact> getIflows() { return iflows; }

    public List<Resource> resourcesOfType(String type) {
        return resources.stream().filter(r -> type.equalsIgnoreCase(r.type())).toList();
    }
}
