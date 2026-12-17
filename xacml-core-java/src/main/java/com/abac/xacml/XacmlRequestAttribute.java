package com.abac.xacml;

/** One attribute value in a request. {@code dataType} is null for PAP's simple JSON, whose values are untyped. */
public record XacmlRequestAttribute(String category, String attributeId, String issuer, String dataType, String text) {
}
