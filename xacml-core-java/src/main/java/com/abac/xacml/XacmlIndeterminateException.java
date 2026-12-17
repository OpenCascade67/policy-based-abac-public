package com.abac.xacml;

/** An evaluation error: the expression, rule or policy becomes Indeterminate with this status. */
public class XacmlIndeterminateException extends RuntimeException {

    private final String statusCode;

    public XacmlIndeterminateException(String statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public String statusCode() {
        return statusCode;
    }

    public static XacmlIndeterminateException processing(String message) {
        return new XacmlIndeterminateException(XacmlIds.Status.PROCESSING_ERROR, message);
    }

    public static XacmlIndeterminateException syntax(String message) {
        return new XacmlIndeterminateException(XacmlIds.Status.SYNTAX_ERROR, message);
    }
}
