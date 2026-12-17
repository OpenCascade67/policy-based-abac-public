package com.abac.xacml;

/** A parameter: a primitive value or a bag of one data type (null: any), or a function. */
public record XacmlParam(String dataType, boolean isBag, boolean isFunction) {

    public static XacmlParam of(String dataType) {
        return new XacmlParam(dataType, false, false);
    }

    public static XacmlParam bag(String dataType) {
        return new XacmlParam(dataType, true, false);
    }

    public static XacmlParam function() {
        return new XacmlParam(null, false, true);
    }

    @Override
    public String toString() {
        return isFunction ? "function" : (dataType == null ? "any" : XacmlIds.DataTypes.shortName(dataType)) + (isBag ? " bag" : "");
    }
}
