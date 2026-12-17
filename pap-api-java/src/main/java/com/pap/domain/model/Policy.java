package com.pap.domain.model;

import com.abac.xacml.model.XacmlDocument;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.UUID;

/** A stored XACML 3.0 Policy or PolicySet with its PAP name and audit data. */
@JsonPropertyOrder({"id", "domainId", "name", "description", "document",
        "createdAt", "createdById", "lastModifiedAt", "lastModifiedById"})
public class Policy extends AuditableEntity implements DomainScoped {

    private UUID domainId = UNASSIGNED;
    private String name = "";
    private String description = "";
    private XacmlDocument document = new XacmlDocument();
    private JsonNode policyDefinition;

    @Override public UUID getDomainId() { return domainId; }
    @Override public void setDomainId(UUID domainId) { this.domainId = domainId == null ? UNASSIGNED : domainId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public XacmlDocument getDocument() { return document; }
    public void setDocument(XacmlDocument document) { this.document = document == null ? new XacmlDocument() : document; }

    /** The pre-XACML format: only read, so stored policies can be upgraded to {@link #getDocument()}. */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    public JsonNode getPolicyDefinition() { return policyDefinition; }
    public void setPolicyDefinition(JsonNode policyDefinition) { this.policyDefinition = policyDefinition; }
}
