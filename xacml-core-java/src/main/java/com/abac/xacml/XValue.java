package com.abac.xacml;

/** One primitive value. {@code raw} holds the parsed form for its data type (see {@link XacmlValues#parse}). */
public record XValue(String dataType, Object raw) {

    @Override
    public String toString() {
        return XacmlValues.format(this);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof XValue v && XacmlValues.areEqual(this, v);
    }

    @Override
    public int hashCode() {
        return dataType.hashCode();
    }
}
