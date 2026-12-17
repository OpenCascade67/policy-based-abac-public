package com.abac.xacml.model;

public class XacmlResultAssignment {

    private String attributeId = "";
    private String category;
    private String issuer;
    private String dataType = "";
    private String value = "";

    public XacmlResultAssignment() {
    }

    public XacmlResultAssignment(String attributeId, String category, String issuer, String dataType, String value) {
        setAttributeId(attributeId);
        this.category = category;
        this.issuer = issuer;
        setDataType(dataType);
        setValue(value);
    }

    public String getAttributeId() { return attributeId; }
    public void setAttributeId(String attributeId) { this.attributeId = attributeId == null ? "" : attributeId; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }

    public String getDataType() { return dataType; }
    public void setDataType(String dataType) { this.dataType = dataType == null ? "" : dataType; }

    public String getValue() { return value; }
    public void setValue(String value) { this.value = value == null ? "" : value; }
}
