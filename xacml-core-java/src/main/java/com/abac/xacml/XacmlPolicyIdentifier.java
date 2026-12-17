package com.abac.xacml;

/** A policy or policy set that produced the decision (the PolicyIdentifierList of the response). */
public record XacmlPolicyIdentifier(boolean isPolicySet, String id, String version) {
}
