package com.abac.xacml.model;

import java.util.UUID;

public class XacmlDesignator {

    /** PAP extension: the Shared Library attribute with this id, resolved when evaluated or exported. */
    private UUID sharedComponentId;
    private String category = "";
    private String attributeId = "";
    private String dataType = "";
    private String issuer;
    private boolean mustBePresent;

    public XacmlDesignator() {
    }

    public XacmlDesignator(String category, String attributeId, String dataType) {
        setCategory(category);
        setAttributeId(attributeId);
        setDataType(dataType);
    }

    public UUID getSharedComponentId() { return sharedComponentId; }
    public void setSharedComponentId(UUID sharedComponentId) { this.sharedComponentId = sharedComponentId; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category == null ? "" : category; }

    public String getAttributeId() { return attributeId; }
    public void setAttributeId(String attributeId) { this.attributeId = attributeId == null ? "" : attributeId; }

    public String getDataType() { return dataType; }
    public void setDataType(String dataType) { this.dataType = dataType == null ? "" : dataType; }

    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }

    public boolean isMustBePresent() { return mustBePresent; }
    public void setMustBePresent(boolean mustBePresent) { this.mustBePresent = mustBePresent; }
}
