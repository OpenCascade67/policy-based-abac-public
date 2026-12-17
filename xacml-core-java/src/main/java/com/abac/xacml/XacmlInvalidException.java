package com.abac.xacml;

import java.util.List;
import java.util.stream.Collectors;

/** The document breaks XACML 3.0 rules; saving was refused. */
public class XacmlInvalidException extends RuntimeException {

    private final List<XacmlIssue> issues;

    public XacmlInvalidException(List<XacmlIssue> issues) {
        super("The policy is not valid XACML 3.0: "
                + issues.stream().filter(XacmlIssue::isError).map(XacmlIssue::toString).collect(Collectors.joining("; ")));
        this.issues = List.copyOf(issues);
    }

    public List<XacmlIssue> issues() {
        return issues;
    }
}
