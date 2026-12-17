package com.abac.xacml.model;

import java.util.List;
import java.util.UUID;

public class XacmlAttributeValue {

    /** PAP extension: the Shared Library value with this id, resolved when evaluated or exported. */
    private UUID sharedComponentId;
    private String dataType = "";
    private String value = "";
    /**
     * PAP extension: a list of values (a bag) instead of {@link #getValue()}. In a match it means "any of these";
     * in an expression it is the type's bag function. Written out as plain XACML when evaluated or exported.
     */
    private List<String> values;

    public XacmlAttributeValue() {
    }

    public XacmlAttributeValue(String dataType, String value) {
        setDataType(dataType);
        setValue(value);
    }

    public UUID getSharedComponentId() { return sharedComponentId; }
    public void setSharedComponentId(UUID sharedComponentId) { this.sharedComponentId = sharedComponentId; }

    public String getDataType() { return dataType; }
    public void setDataType(String dataType) { this.dataType = dataType == null ? "" : dataType; }

    public String getValue() { return value; }
    public void setValue(String value) { this.value = value == null ? "" : value; }

    public List<String> getValues() { return values; }
    public void setValues(List<String> values) { this.values = values == null ? null : new java.util.ArrayList<>(values); }
}
