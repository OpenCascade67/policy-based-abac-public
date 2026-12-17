package com.abac.xacml.model;

/** PolicyIdReference or PolicySetIdReference: the id plus optional version constraints (patterns such as "1.*"). */
public class XacmlIdReference {

    private String id = "";
    private String version;
    private String earliestVersion;
    private String latestVersion;

    public XacmlIdReference() {
    }

    public XacmlIdReference(String id) {
        setId(id);
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id == null ? "" : id; }

    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }

    public String getEarliestVersion() { return earliestVersion; }
    public void setEarliestVersion(String earliestVersion) { this.earliestVersion = earliestVersion; }

    public String getLatestVersion() { return latestVersion; }
    public void setLatestVersion(String latestVersion) { this.latestVersion = latestVersion; }
}
