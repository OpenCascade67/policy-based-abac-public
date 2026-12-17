package com.abac.xacml;

/** A problem the validator found: an error blocks saving, a warning does not. */
public record XacmlIssue(boolean isError, String location, String message) {

    @Override
    public String toString() {
        return location + ": " + message;
    }
}
